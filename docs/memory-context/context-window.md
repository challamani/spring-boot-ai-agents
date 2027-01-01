---
title: "8. Managing the context window"
parent: "Part 2: Memory and context"
nav_order: 3
---

# 8. Managing the context window
{: .no_toc }

Goal: keep long conversations useful without overflowing the model. You will implement a **summarising memory**
(a `ChatMemory` that compresses old turns) in both frameworks and plug it into `POST /api/context/chat`.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Why a window is not enough

Every call sends `system prompt + memory + tool schemas + new message` and the model must also fit its **answer**
into the same budget. A sliding window drops the *oldest* messages first, which are often the most important:
the user's name, the goal of the conversation, decisions already taken.

{: .warning }
**Ollama truncates silently.** If the prompt is longer than the model's context size (`num_ctx`), Ollama drops the
beginning of the prompt without returning an error (only its server log shows a warning). The agent simply "forgets"
the system prompt and you get
confusing behaviour. Set `num_ctx` explicitly (the examples use 8192: `app.ollama.num-ctx` /
`spring.ai.ollama.chat.options.num-ctx`) and keep your memory well below it.

## A token budget you can reason about

Rule of thumb: 1 token is about 4 English characters (~0.75 words).

| Part of the prompt | Typical size |
|--------------------|--------------|
| System prompt | 100-400 tokens |
| Tool schemas | 50-150 tokens **per tool** |
| Memory | whatever you allow |
| New user message | 20-500 tokens |
| Reserved for the answer | 500-1000 tokens |

With `num_ctx = 8192`, five tools and a 300-token system prompt you have roughly 6k tokens for memory. At ~60 tokens
per message that is **~100 messages of short chat**, but only ~10 messages if tool results are verbose. Measure
instead of guessing: log `prompt_eval_count` from Ollama's response, or count characters / 4 in a test.

## Strategies

| Strategy | Idea | Use when |
|----------|------|----------|
| Sliding window | Keep the last *N* messages | Short tasks, cheap |
| Token window | Keep as many recent messages as fit a token budget | Messages vary wildly in size (LangChain4j `TokenWindowChatMemory`) |
| **Summarise** | Fold old messages into a rolling summary | Long conversations where early facts matter |
| Facts extraction | Store facts outside the chat ([chapter 9]({{ site.baseurl }}/memory-context/long-term-memory/)) | Preferences and identity that must survive forever |
| Trim tool output | Shorten tool results before they enter memory | Tools that return large payloads |

## Summarising memory: the design

```text
messages: m1 m2 m3 m4 m5 m6 m7 m8 ... m13
                                     ^ more than `trigger` (12)  -> compact
summary  = summarise(oldSummary, m1..m9)                        (one extra LLM call)
memory   = [system + "Summary: ..."] + m10 m11 m12 m13          (keepRecent = 4)
```

Configuration (`application.yml`):

```yaml
app:
  memory:
    summary-trigger: 12     # compact when more than this many messages
    summary-keep-recent: 4  # target number to keep verbatim afterwards
```

Design decisions worth copying:

1. **The summary is *rolling*:** the summariser receives the previous summary plus only the *new* evicted messages, so
   its input stays small and bounded.
2. **Recent messages stay verbatim.** The model needs exact wording for the last turns.
3. **The summary lives in the system message.** It is instructions-grade context, not a fake user turn.
4. **Compaction happens on write, not on read**, so reads are cheap and the cost is paid once per *N* messages.
5. **The summariser is just another small agent** with its own prompt (max 120 words, keep names/numbers/decisions).

## LangChain4j implementation

`SummarizingChatMemory implements ChatMemory` (`id()`, `add()`, `messages()`, `clear()`):

```java
public class SummarizingChatMemory implements ChatMemory {

    private SystemMessage system;                       // pinned, replaced on every call
    private String summary = "";
    private final List<ChatMessage> recent = new ArrayList<>();

    @Override
    public synchronized void add(ChatMessage message) {
        if (message instanceof SystemMessage sm) { system = sm; return; }
        recent.add(message);
        if (recent.size() > trigger) compact();
    }

    private void compact() {
        int cut = recent.size() - keepRecent;
        if (recent.get(cut) instanceof ToolExecutionResultMessage) {
            int afterResults = cut;
            while (afterResults < recent.size()
                    && recent.get(afterResults) instanceof ToolExecutionResultMessage) afterResults++;
            if (afterResults < recent.size() && recent.get(afterResults) instanceof AiMessage) {
                cut = afterResults;
            } else {
                while (cut > 0 && recent.get(cut) instanceof ToolExecutionResultMessage) cut--;
            }
        }
        if (cut == 0) return;
        List<ChatMessage> evicted = new ArrayList<>(recent.subList(0, cut));
        String replacement = summarizer.apply(summary, evicted);
        recent.subList(0, cut).clear();
        summary = replacement;
    }

    @Override
    public synchronized List<ChatMessage> messages() {
        String systemText = system == null ? "" : system.text();
        if (!summary.isBlank()) {
            systemText += "\n\nSummary of the earlier conversation (trust it as context):\n" + summary;
        }
        List<ChatMessage> result = new ArrayList<>();
        if (!systemText.isBlank()) result.add(SystemMessage.from(systemText.strip()));
        result.addAll(recent);
        return result;
    }
    // clear(), id() ...
}
```

> - **Rule:** a model API needs every tool *result* to follow the assistant message that *requested* it.
> - **Trap:** if compaction cuts between the two, the conversation is malformed; models may error out or answer nonsense.
> - **Fix:** when an assistant message follows the results, the cut moves past the completed exchange. Otherwise it moves
>   back to keep the request and all its results. If nothing can be evicted, compaction waits.
> - **Consequence:** `keepRecent` is a target, not a strict limit.
> - **Tests:** `neverStartsRecentHistoryWithAnOrphanToolResult` and `keepsTheToolRequestAndMultipleResultsTogether`. Any
>   custom eviction policy must respect this rule.
{: .beyond-docs }

The summariser is a declarative service:

{% raw %}
```java
public interface ConversationSummarizer {

    @SystemMessage("""
            You maintain a rolling summary of a conversation. Keep names, preferences, numbers,
            decisions and open questions. Drop small talk. Reply with the summary only, max 120 words.
            """)
    @UserMessage("""
            Existing summary:
            {{summary}}

            New messages to fold in:
            {{messages}}
            """)
    String summarize(@V("summary") String summary, @V("messages") String messages);
}
```
{% endraw %}

Because a `ChatMemory` instance holds one conversation, `ContextAgentRegistry` creates one per session and caches it:

```java
var memory = new SummarizingChatMemory(sessionId, trigger, keepRecent,
        (summary, evicted) -> summarizer.summarize(
                summary.isBlank() ? "(none)" : summary, SummarizingChatMemory.render(evicted)));

ContextAgent agent = AiServices.builder(ContextAgent.class)
        .chatModel(model)
        .chatMemory(memory)      // a single memory is fine here: the agent itself is per session
        .tools(facts)
        .build();
```

## Spring AI implementation

`ChatMemory` in Spring AI is keyed by conversation id, so **one instance serves all users**:

```java
public class SummarizingChatMemory implements ChatMemory {

    private final Map<String, State> conversations = new ConcurrentHashMap<>();

    @Override
    public void add(String conversationId, List<Message> messages) {
        State s = conversations.computeIfAbsent(conversationId, id -> new State());
        synchronized (s) {
            // System messages are re-sent by the ChatClient on every call; never store them.
            messages.stream().filter(m -> m.getMessageType() != MessageType.SYSTEM).forEach(s.recent::add);
            if (s.recent.size() > trigger) {
                List<Message> head = s.recent.subList(0, s.recent.size() - keepRecent);
                List<Message> evicted = List.copyOf(head);
                String replacement = summarizer.apply(s.summary, evicted);
                head.clear();
                s.summary = replacement;
            }
        }
    }

    @Override
    public List<Message> get(String conversationId) {
        // [SystemMessage("Summary of the earlier conversation ...")] + recent messages
    }
    // clear(conversationId)
}
```

No orphan-tool-result handling is needed here: Spring AI runs the tool loop *inside* the model call, and the
memory advisor only stores the user message and the final assistant answer.

Plug it in exactly where `MessageWindowChatMemory` was used. The summariser is a second `ChatClient` with its own
system prompt (`builder.clone()` keeps it independent of the main one):

```java
this.summarizerClient = builder.clone().defaultSystem("You maintain a rolling summary ...").build();
this.memory = new SummarizingChatMemory(trigger, keepRecent, this::summarize);
this.client = builder
        .defaultSystem("You are a personal assistant with two kinds of memory. ...")
        .defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build())
        .build();
```

## Try it

Use a small trigger to see compaction quickly:

```bash
OLLAMA_MODEL=llama3.2 mvn spring-boot:run -Dspring-boot.run.arguments="--app.memory.summary-trigger=4 --app.memory.summary-keep-recent=2"

for m in "I am Priya, a backend developer in Pune." "I mostly use Java and Kotlin." \
         "I am learning about AI agents." "Today I want to study memory." "Which languages do I use?"; do
  curl -s localhost:8080/api/context/chat -H 'Content-Type: application/json' \
    -d "{\"sessionId\":\"demo\",\"message\":\"$m\"}"; echo
done
```

By the fifth message the first ones have been folded into the summary, yet the agent can still answer about
Java and Kotlin. Enable `logging.level.dev.langchain4j=DEBUG` (or `org.springframework.ai=DEBUG`) to see the prompts.

## Verify with a test

`summarisingMemoryCompressesOldTurnsAndStillCarriesThem` uses a fake LLM that answers the summariser with a known
string, sends five turns, and asserts that the last *agent* prompt contains that summary in the system message and
stays small. Unit tests in `SummarizingChatMemoryTest` cover thresholds, isolation between conversations and
system-message handling without any model.

## Limits of summarisation

- The summary can **drop or distort** details. Do not rely on it for facts that must be exact: use
  [long-term memory]({{ site.baseurl }}/memory-context/long-term-memory/).
- Compaction adds a model call, so that turn is slower. For latency-critical apps compact asynchronously.
- The example keeps the summary **in memory only**. To persist it, save `summary` next to the messages in your store.

Next: [long-term memory]({{ site.baseurl }}/memory-context/long-term-memory/).
