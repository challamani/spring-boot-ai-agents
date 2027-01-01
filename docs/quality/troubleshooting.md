---
title: "15. Troubleshooting"
parent: "Part 4: Quality and production"
nav_order: 2
---

# 15. Troubleshooting
{: .no_toc }

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Connectivity

| Symptom | Cause | Fix |
|---------|-------|-----|
| `Connection refused` on the first request | Ollama not running | `ollama serve` (or start the service/container); check `curl localhost:11434/api/tags` |
| Works in terminal, fails from a dev container | `localhost` is the container | `OLLAMA_BASE_URL=http://host.docker.internal:11434` |
| `model 'llama3.2' not found` | Model not pulled | `ollama pull llama3.2`, check `ollama list` |
| Timeout on the very first call | Model is loading into RAM | Wait; raise `app.ollama.timeout-seconds`; warm up with one `curl` |
| Everything is very slow | CPU-only inference, or model too big for RAM (swapping) | Use a smaller model or quantisation; close other apps |

## Tool calling

| Symptom | Cause | Fix |
|---------|-------|-----|
| `does not support tools` | Model without tool support | Use `llama3.2`, `llama3.1`, `qwen2.5` |
| Agent never calls the tool, answers from imagination | Weak prompt or description | Tell it "Use the provided tools. Never invent..."; improve `@Tool` text; use a larger model |
| Tool called with wrong argument (`ord 1001`) | Model paraphrases | Normalise inputs inside the tool; describe the format with an example |
| Endless tool calling | Tool result does not answer the question | Return clear "not found" text; cap loops (LangChain4j: `maxSequentialToolsInvocations`) |
| Tool throws and the answer is garbage | Exception text is opaque | Catch and return a helpful sentence |

## Memory

| Symptom | Cause | Fix |
|---------|-------|-----|
| Users see each other's history | One shared memory (`chatMemory`) or missing conversation id | LangChain4j: `chatMemoryProvider`; Spring AI: always pass `CONVERSATION_ID` |
| Agent forgets the system prompt in long chats | Prompt exceeded `num_ctx`, Ollama truncated it | Raise `num-ctx`, shrink the window, use [summarising memory]({{ site.baseurl }}/memory-context/context-window/) |
| Error about tool results / role ordering after trimming | Eviction cut a tool request from its result | Keep request and result together ([chapter 8]({{ site.baseurl }}/memory-context/context-window/)) |
| Memory gone after restart | Default store is in memory | [Persistent store]({{ site.baseurl }}/memory-context/persistent-memory/) |
| Summary contains wrong details | Small summariser model | Lower temperature, raise the word limit, or keep critical facts in [long-term memory]({{ site.baseurl }}/memory-context/long-term-memory/) |

## Structured output

| Symptom | Cause | Fix |
|---------|-------|-----|
| JSON parse error | Model wrapped JSON in prose or markdown fences | Catch and fall back; use a larger model; temperature 0 |
| Enum returns null / wrong | Model adds punctuation or words | Parse tolerantly (`contains`), like the Spring AI `RouterAgent` |

## Build and test

| Symptom | Cause | Fix |
|---------|-------|-----|
| `mvn test` hangs or fails offline | You ran `-Plive` | Run plain `mvn test` (fake model) |
| Spring AI test: tools never run with a fake model | Fake model does not execute the tool loop, or its `getDefaultOptions()` is not `ToolCallingChatOptions` | See [testing]({{ site.baseurl }}/quality/testing/) |
| `UnsupportedClassVersionError` | Java older than 21 | Use JDK 21+ |

## Quick diagnostic recipe

1. `curl` Ollama directly (chapter 2). Does it answer?
2. Turn on debug logging for the framework and read the **actual prompt** (system prompt, memory, tools).
3. Reproduce with the fake model: can your code produce the right flow when the model behaves?
4. If yes, the remaining problem is the **model or prompt**: change one at a time.
