---
title: "6. Conversation memory"
parent: "Part 2: Memory and context"
nav_order: 1
---

# 6. Conversation memory
{: .no_toc }

Goal: `POST /api/memory/chat` remembers what each user said earlier, and two users never see each other's history.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## How it works

```text
call 1: [system] [user: My name is Ana]                       -> "Nice to meet you, Ana"
call 2: [system] [user: My name is Ana] [ai: Nice ...] [user: What is my name?]   -> "Ana"
```

Memory stores the messages of each turn under a **conversation id** and prepends them on the next call. A
**sliding window** keeps only the last *N* messages so the prompt cannot grow forever. System messages are
pinned: they are never evicted.

## LangChain4j

The agent method receives the id with `@MemoryId`:

```java
public interface MemoryAgent {

    @SystemMessage("You are a helpful assistant. Use the conversation so far to answer follow-up questions.")
    String chat(@MemoryId String sessionId, @UserMessage String message);
}
```

A `ChatMemoryProvider` creates one `ChatMemory` per id, on demand:

```java
@Bean
MemoryAgent memoryAgent(ChatModel model, ChatMemoryStore store, @Value("${app.memory.window-size}") int window) {
    return AiServices.builder(MemoryAgent.class)
            .chatModel(model)
            .chatMemoryProvider(id -> MessageWindowChatMemory.builder()
                    .id(id)
                    .maxMessages(window)
                    .chatMemoryStore(store)   // where messages live (chapter 7)
                    .build())
            .build();
}
```

{: .warning }
Use `chatMemoryProvider`, not `chatMemory`, for multi-user apps. `chatMemory(...)` creates **one** memory shared by all
callers: a classic data-leak bug.

## Spring AI

Memory is an **advisor** that wraps the call. The conversation id travels as an advisor parameter:

```java
@Component
public class MemoryAgent {

    private final ChatClient client;

    public MemoryAgent(ChatClient.Builder builder, ChatMemoryRepository repository,
                       @Value("${app.memory.window-size}") int window) {
        ChatMemory memory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)   // where messages live (chapter 7)
                .maxMessages(window)
                .build();
        this.client = builder
                .defaultSystem("You are a helpful assistant. Use the conversation so far to answer follow-up questions.")
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build())
                .build();
    }

    public String chat(String sessionId, String message) {
        return client.prompt()
                .user(message)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sessionId))
                .call()
                .content();
    }
}
```

{: .warning }
If you forget the `CONVERSATION_ID` parameter, Spring AI uses the id `default` for everyone, so all users share one
history.

## Try it

```bash
curl -s localhost:8080/api/memory/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"ana","message":"My name is Ana and I love Java."}'

curl -s localhost:8080/api/memory/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"ana","message":"What is my name?"}'

# a different user does not know Ana:
curl -s localhost:8080/api/memory/chat -H 'Content-Type: application/json' \
  -d '{"sessionId":"bob","message":"What is my name?"}'
```

If `sessionId` is omitted the server generates one and returns it; send it back on the next call.

## Choosing the window size

`window-size` counts **messages** (one question + one answer = 2), not tokens. Rough guide for a 4k-8k token
local model: 10-20 messages. Chapter 8 explains how to measure and what to do when a window is not enough.

## Verify with a test

`windowMemoryReplaysHistoryPerSession` sends three requests (ana, bob, ana) to a fake LLM and asserts that the third
prompt contains Ana's first message and **not** Bob's. Testing for isolation is the most valuable memory test.

Next: [persist the memory]({{ site.baseurl }}/memory-context/persistent-memory/).
