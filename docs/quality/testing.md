---
title: "14. Testing agents"
parent: "Part 4: Quality and production"
nav_order: 1
---

# 14. Testing agents
{: .no_toc }

"How do I test something non-deterministic?" Split the question: test **your code** deterministically with a fake
model, and **sample the real model** separately with loose assertions.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## The test pyramid for agents

| Layer | Model | Runs in CI? | What it proves |
|-------|-------|-------------|----------------|
| Unit: memory, stores, parsers | none | yes | Algorithms (`SummarizingChatMemoryTest`, `File*StoreTest`) |
| Integration through REST | **scripted fake** | yes | Prompts, tool round-trips, memory isolation, orchestration logic (`AgentsApiTest`) |
| Live | real Ollama | no (`-Plive`) | The model can actually do the job (`OllamaLiveTest`) |

> - Replace the real model with a **scripted fake**; the whole agent stack then runs offline in seconds.
> - Assert on the **exact prompts** the model received, not only on its replies.
> - This is the approach used by both `AgentsApiTest` integration suites; unit tests need no model, and live tests use real Ollama.
{: .beyond-docs }

## The scripted chat model

A "model" is just `request -> assistant message`. The fake records every request and answers from a function you set per test.

### LangChain4j

```java
public class ScriptedChatModel implements ChatModel {

    public final List<ChatRequest> requests = new CopyOnWriteArrayList<>();
    private volatile Function<ChatRequest, AiMessage> script = r -> AiMessage.from("default");

    public void script(Function<ChatRequest, AiMessage> script) { this.script = script; }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        requests.add(request);
        return ChatResponse.builder().aiMessage(script.apply(request)).build();
    }

    public static AiMessage toolCall(String name, String jsonArgs) {
        return AiMessage.from(ToolExecutionRequest.builder().id("call-" + name).name(name).arguments(jsonArgs).build());
    }
    // helpers: system(request), lastUser(request), hasToolResult(request), lastToolResult(request)
}
```

`AiServices` runs the tool loop itself: when the script returns a tool request, LangChain4j executes your `@Tool`
method and calls the fake again with the result.

### Spring AI

In Spring AI the **chat model** drives the tool loop (`OllamaChatModel` delegates to a `ToolCallingManager`). A fake
model must do the same, otherwise your `@Tool` methods never run:

```java
@Override
public ChatResponse call(Prompt prompt) {
    requests.add(prompt);
    ChatResponse response = new ChatResponse(List.of(new Generation(script.apply(prompt))));
    if (response.hasToolCalls()) {
        ToolExecutionResult result = toolCallingManager.executeToolCalls(prompt, response);
        return call(new Prompt(result.conversationHistory(), prompt.getOptions()));
    }
    return response;
}

@Override
public ChatOptions getDefaultOptions() {
    return ToolCallingChatOptions.builder().build();   // tells ChatClient that tools are supported
}
```

## Swapping it into a Spring Boot test

```java
@SpringBootTest
@AutoConfigureMockMvc
class AgentsApiTest {

    @TestConfiguration
    static class FakeLlm {
        @Bean @Primary
        ScriptedChatModel scriptedChatModel() { return new ScriptedChatModel(); }
    }
    ...
}
```

`@Primary` makes every agent use the fake, with no changes to production code: that is why agents depend on the
model **interface** (`ChatModel`), never on Ollama classes.

## Patterns for writing scripts

**Branch on the system prompt** to script a multi-agent flow with a single fake:

```java
llm.script(r -> {
    String sys = ScriptedChatModel.system(r);
    if (sys.contains("planner"))          return AiMessage.from("- intro\n- body");
    if (sys.contains("strict reviewer"))  return AiMessage.from("{\"approved\":true,\"feedback\":\"\"}");
    ...
});
```

**Script a tool call, then the final answer** by checking whether a tool result is already in the prompt:

```java
llm.script(r -> ScriptedChatModel.hasToolResult(r)
        ? AiMessage.from("Your order: " + ScriptedChatModel.lastToolResult(r))
        : ScriptedChatModel.toolCall("orderStatus", "{\"orderId\":\"ord-1001\"}"));
```

**Assert on what the model received**, not only what it returned:

```java
assertThat(last.messages()).contains(UserMessage.from("My name is Ana"));
assertThat(last.messages()).doesNotContain(UserMessage.from("I like Go"));   // isolation
```

## What to test (checklist)

- [ ] System prompt reaches the model
- [ ] Each tool runs with the model-supplied arguments, and the result goes back to the model
- [ ] **Memory isolation** between two sessions
- [ ] Compaction triggers and the summary is sent on the next call
- [ ] Every loop is bounded; every parser has a fallback
- [ ] Invalid input returns `400`
- [ ] Path/key sanitisation of any store

## Live tests against Ollama

```bash
mvn test -Plive
```

Rules for live tests:

1. **Loose assertions** (`containsIgnoringCase("paris")`), never exact equality.
2. **Skip, do not fail, when Ollama is absent** (`assumeThat(ollamaIsUp)`), so the suite is safe on any machine.
3. Keep them few and cheap; use them as a smoke test after changing the model, prompts or framework version.
4. Keep them out of the default build (Maven `surefire` `excludes` `**/*LiveTest.java`; the `live` profile includes only those).

## Running in CI

The GitHub Actions workflow (`.github/workflows/ci.yml`) runs `mvn verify` for both projects with the default profile:
deterministic, no Ollama, no secrets. Running a real model in CI is possible but slow and flaky: run live tests locally
or on a schedule on a self-hosted runner.

Next: [troubleshooting]({{ site.baseurl }}/quality/troubleshooting/).
