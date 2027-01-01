---
title: "4. Your first agent"
parent: "Part 1: Fundamentals"
nav_order: 4
---

# 4. Your first agent
{: .no_toc }

Goal: a stateless chat agent behind `POST /api/basic/chat`. Each request is independent; the agent has a role but
no memory and no tools.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Step 1 - Dependencies

**LangChain4j** (`examples/langchain4j-agents/pom.xml`). Note that we use the plain library, not a starter: you
see exactly what is created and can unit-test it.

```xml
<dependency>
  <groupId>dev.langchain4j</groupId><artifactId>langchain4j</artifactId><version>1.0.1</version>
</dependency>
<dependency>
  <groupId>dev.langchain4j</groupId><artifactId>langchain4j-ollama</artifactId><version>1.0.1-beta6</version>
</dependency>
```

**Spring AI** (`examples/spring-ai-agents/pom.xml`): import the BOM and add the Ollama starter.

```xml
<dependencyManagement>
  <dependencies>
    <dependency>
      <groupId>org.springframework.ai</groupId><artifactId>spring-ai-bom</artifactId>
      <version>1.0.3</version><type>pom</type><scope>import</scope>
    </dependency>
  </dependencies>
</dependencyManagement>

<dependency>
  <groupId>org.springframework.ai</groupId><artifactId>spring-ai-starter-model-ollama</artifactId>
</dependency>
```

## Step 2 - Connect to the model

### LangChain4j

One bean creates the `ChatModel`. Every agent depends on that interface, never on Ollama, which is what makes
the fake LLM in [chapter 14]({{ site.baseurl }}/quality/testing/) possible.

```java
@Configuration
public class LlmConfig {

    @Bean
    ChatModel chatModel(@Value("${app.ollama.base-url}") String baseUrl,
                        @Value("${app.ollama.model}") String model,
                        @Value("${app.ollama.temperature}") double temperature,
                        @Value("${app.ollama.timeout-seconds}") long timeoutSeconds,
                        @Value("${app.ollama.num-ctx}") int numCtx) {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl).modelName(model)
                .temperature(temperature)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .numCtx(numCtx)          // context size requested from Ollama (chapter 8)
                .build();
    }
}
```

```yaml
app:
  ollama:
    base-url: ${OLLAMA_BASE_URL:http://localhost:11434}
    model: ${OLLAMA_MODEL:llama3.2}
    temperature: 0.2
    timeout-seconds: 120
    num-ctx: 8192
```

### Spring AI

Nothing to write: the starter creates the `OllamaChatModel` and a `ChatClient.Builder` from properties.

```yaml
spring:
  ai:
    ollama:
      base-url: ${OLLAMA_BASE_URL:http://localhost:11434}
      chat:
        options:
          model: ${OLLAMA_MODEL:llama3.2}
          temperature: 0.2
          num-ctx: 8192          # context size requested from Ollama (chapter 8)
```

{: .tip }
Spring AI can also download a missing model at startup with `spring.ai.ollama.init.pull-model-strategy:
when_missing`. It is off in the examples so the app (and its tests) never need the network.

## Step 3 - Write the agent

### LangChain4j: an interface

```java
public interface BasicAgent {

    @SystemMessage("You are a concise, friendly assistant. Answer in at most three sentences.")
    String chat(String message);
}
```

```java
@Bean
BasicAgent basicAgent(ChatModel model) {
    return AiServices.create(BasicAgent.class, model);
}
```

`AiServices` generates a proxy: it builds the prompt (system message + your argument), calls the model and
converts the answer to the return type.

### Spring AI: a ChatClient

```java
@Component
public class BasicAgent {

    private final ChatClient client;

    public BasicAgent(ChatClient.Builder builder) {
        this.client = builder
                .defaultSystem("You are a concise, friendly assistant. Answer in at most three sentences.")
                .build();
    }

    public String chat(String message) {
        return client.prompt().user(message).call().content();
    }
}
```

`ChatClient.Builder` is a *prototype* bean: every agent gets its own builder, so one agent's `defaultSystem` never
leaks into another.

## Step 4 - Expose it

The controller is identical in both projects:

```java
@PostMapping("/basic/chat")
ChatResponse basic(@RequestBody ChatRequest req) {
    return new ChatResponse(null, basic.chat(req.message()));
}
```

Try it:

```bash
curl -s localhost:8080/api/basic/chat -H 'Content-Type: application/json' \
  -d '{"message":"What is a Spring bean?"}'
```

An empty `message` returns `400` (validated in the `ChatRequest` record constructor).

## Prompting basics that matter for agents

| Lever | Guidance |
|-------|----------|
| **System prompt** | State the role, the output format and what to do when unsure. Rules like "never invent ids" measurably reduce hallucinated tool arguments. |
| **Temperature** | Use `0.0-0.3` for agents that call tools or produce structured output; raise it only for creative writing. |
| **Length limits** | Ask for a maximum ("at most three sentences"). Small models ramble, and every token costs latency on CPU. |
| **Timeouts** | The first call loads the model. Keep the HTTP timeout generous (120 s in the examples). |

## Checkpoint

- `POST /api/basic/chat` answers questions.
- You know where the model is configured and why agents depend on an interface.

Next: [give the agent tools]({{ site.baseurl }}/fundamentals/tools/).
