---
title: "9. Long-term memory"
parent: "Part 2: Memory and context"
nav_order: 4
---

# 9. Long-term memory
{: .no_toc }

Goal: the agent stores **durable facts** (name, city, preferences) outside the conversation and recalls them on
demand, so they never scroll out of the window and are never distorted by summarisation.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Short-term vs. long-term

| | Conversation memory (ch. 6-8) | Long-term facts (this chapter) |
|---|---|---|
| Scope | One conversation | One user, across conversations |
| Content | Raw messages / summary | Small explicit `key: value` facts |
| Written by | The framework, automatically | The **model**, by calling a tool |
| Read by | Injected into every prompt | The model, by calling a tool, **only when needed** |
| Size | Bounded by the window | Tiny per fact, read on demand |

Putting facts behind tools keeps the prompt small: the agent pays tokens only when it needs the facts.

## The tools

The class has two tools and one state map. Note that the **user is not a tool parameter**: each instance belongs to
exactly one user, so the model cannot read or overwrite someone else's facts.

### LangChain4j

```java
public class UserFactTools {

    private final Map<String, String> facts = new ConcurrentHashMap<>();

    @Tool("Stores a durable fact about the user (name, city, preference...). Use a short lowercase key.")
    public String rememberFact(@P("short key, e.g. 'favorite_language'") String key,
                               @P("the value to remember") String value) {
        facts.put(key.trim().toLowerCase(), value);
        return "Stored " + key;
    }

    @Tool("Returns all durable facts stored about the user, one 'key: value' per line.")
    public String recallFacts() { ... }
}
```

(Spring AI version: the same class with `@Tool(description = ...)` / `@ToolParam`.)

## Binding the tools to the right user

> - **LangChain4j:** tools are fixed when the service is built, so the example builds one agent per session.
> - **Spring AI:** tools can be bound on each call, so one agent serves everyone.
> - **Common shortcut to avoid:** passing `userId` as a tool argument. The model would then decide whose data to touch.
{: .beyond-docs }

### LangChain4j: one agent per session

Tools are fixed when `AiServices` builds the proxy, so build one agent (with its own memory and its own
`UserFactTools`) per session and cache it:

```java
public Session session(String sessionId) {
    return sessions.computeIfAbsent(sessionId, this::create);
}

private Session create(String sessionId) {
    var memory = new SummarizingChatMemory(sessionId, trigger, keepRecent, ...);
    var facts = new UserFactTools();
    ContextAgent agent = AiServices.builder(ContextAgent.class)
            .chatModel(model).chatMemory(memory).tools(facts).build();
    return new Session(agent, memory, facts);
}
```

### Spring AI: bind tools per call

`ChatClient` accepts tools on each request, so a single agent serves everyone:

```java
public String chat(String sessionId, String message) {
    return client.prompt()
            .user(message)
            .tools(facts(sessionId))                       // tools bound per call = per user
            .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sessionId))
            .call()
            .content();
}

public UserFactTools facts(String sessionId) {
    return factsByUser.computeIfAbsent(sessionId, id -> new UserFactTools());
}
```

## Teach the agent to use them

The system prompt is what makes the behaviour reliable. It states *when* to write and *when* to read:

```text
You are a personal assistant with two kinds of memory.
1) The conversation history (older parts may be condensed into a summary).
2) Durable facts, accessible ONLY through the tools rememberFact and recallFacts.
When the user tells you something worth keeping across sessions, call rememberFact.
When asked about the user personally, call recallFacts before answering.
```

## Try it

```bash
curl -s localhost:8080/api/context/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"priya","message":"I am Priya and I live in Pune. Please remember that."}'

curl -s localhost:8080/api/context/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"priya","message":"Where do I live?"}'
```

## Verify with a test

`longTermFactsAreStoredThroughToolsAndAreIsolatedPerSession` scripts the fake LLM to emit a
`rememberFact(city, Lisbon)` tool call, then asserts that session `f1` contains the fact and session `f2` is empty.
It checks your wiring and isolation deterministically: whether a *real* model decides to call the tool is what the
live test `contextAgentRemembersAcrossTurns` samples.

## Going further

- **Persist the facts.** The example keeps them in a `ConcurrentHashMap`. Replace the map with a table
  `(user_id, key, value, updated_at)`; the tool signatures do not change.
- **Semantic recall.** When facts grow past a few dozen, stop returning all of them: store embeddings and add a
  `searchFacts(query)` tool backed by a vector store (both frameworks integrate one).
- **Privacy.** Facts are personal data: add deletion (`forgetFact`), retention limits and never store secrets.
- **Write confirmation.** For sensitive facts, have the agent ask the user before calling `rememberFact`.

Next: [orchestration]({{ site.baseurl }}/orchestration/).
