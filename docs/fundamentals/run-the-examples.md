---
title: "3. Get and run the examples"
parent: "Part 1: Fundamentals"
nav_order: 3
---

# 3. Get and run the examples
{: .no_toc }

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Step 1 - Clone

```bash
git clone https://github.com/challamani/spring-boot-ai-agents.git
cd spring-boot-ai-agents/examples
```

## Step 2 - Run the tests (no Ollama needed)

The default test suite uses a **scripted fake LLM**, so it is fast, deterministic and works offline. It proves that
your wiring, tools, memory and orchestration logic are correct. See [Testing agents]({{ site.baseurl }}/quality/testing/).

```bash
cd langchain4j-agents && mvn test          # 18 tests
cd ../spring-ai-agents && mvn test         # 18 tests
```

## Step 3 - Start an app against your local Ollama

Make sure [Ollama is running]({{ site.baseurl }}/fundamentals/ollama-setup/), then in **one** of the folders:

```bash
mvn spring-boot:run
```

| Project | Port |
|---------|------|
| `langchain4j-agents` | 8080 |
| `spring-ai-agents` | 8081 |

The two ports differ so you can run both side by side and compare answers.

## Step 4 - Call it

```bash
# pick one
BASE=http://localhost:8080     # LangChain4j
# BASE=http://localhost:8081   # Spring AI

curl -s $BASE/api/basic/chat -H 'Content-Type: application/json' \
  -d '{"message":"Explain dependency injection in two sentences."}'
```

Response:

```json
{"sessionId":null,"reply":"Dependency injection is a design pattern where ..."}
```

## Step 5 - (Optional) Run the live tests against Ollama

Live tests call the real model. They are excluded from the normal build and skip themselves if Ollama is not
reachable.

```bash
mvn test -Plive
```

{: .note }
LLM output is non-deterministic, so live tests assert loosely (for example "the answer contains *Paris*"). If a
live test is flaky with a 3B model, retry or switch to a larger model with `OLLAMA_MODEL`.

## Project layout (same in both projects)

```text
src/main/java/io/github/challamani/agents/
  AgentController.java        REST endpoints for every chapter
  basics/BasicAgent            chapter 4
  tools/OrderTools, SupportAgent                    chapter 5
  memory/MemoryAgent, File*Store/Repository         chapters 6-7
  memory/SummarizingChatMemory, ContextAgent...     chapters 8-9
  orchestration/*Agent, ArticlePipeline, AgentRouter chapters 10-13
src/test/java/...
  ScriptedChatModel            fake LLM used by AgentsApiTest
  AgentsApiTest                end-to-end tests through the REST layer
  OllamaLiveTest               optional, real Ollama (-Plive)
```

{: .tip }
Read `AgentsConfig.java` (LangChain4j) top to bottom: it wires every agent in chapter order. In the Spring AI
project each agent is a `@Component`, so the constructors are the wiring.
