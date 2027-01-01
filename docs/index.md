---
title: Home
layout: home
nav_order: 1
permalink: /
---

# Building AI Agents with Spring Boot
{: .fs-9 }

A hands-on, step-by-step guide to building **AI agents in Java** with **LangChain4j** and **Spring AI**.
Everything runs **locally on [Ollama](https://ollama.com)**: no API keys, no cloud bills, and every example
is covered by automated tests.
{: .fs-6 .fw-300 }

[Start with the fundamentals]({{ site.baseurl }}/fundamentals/){: .btn .btn-primary .fs-5 .mb-4 .mb-md-0 .mr-2 }
[View the code](https://github.com/challamani/spring-boot-ai-agents){: .btn .fs-5 .mb-4 .mb-md-0 }

---

## Official documentation

This guide **complements** the official documentation. Read the reference pages for the API you use, and come back
here for the step-by-step wiring.

| Project | Start here | Topics used in this guide |
|---------|-----------|---------------------------|
| **LangChain4j** | [docs.langchain4j.dev](https://docs.langchain4j.dev/) | [AI Services](https://docs.langchain4j.dev/tutorials/ai-services), [Chat memory](https://docs.langchain4j.dev/tutorials/chat-memory), [Tools](https://docs.langchain4j.dev/tutorials/tools), [Ollama](https://docs.langchain4j.dev/integrations/language-models/ollama) |
| **Spring AI** | [docs.spring.io/spring-ai](https://docs.spring.io/spring-ai/reference/) | [ChatClient](https://docs.spring.io/spring-ai/reference/api/chatclient.html), [Chat memory](https://docs.spring.io/spring-ai/reference/api/chat-memory.html), [Tool calling](https://docs.spring.io/spring-ai/reference/api/tools.html), [Ollama chat](https://docs.spring.io/spring-ai/reference/api/chat/ollama-chat.html), [Building effective agents](https://docs.spring.io/spring-ai/reference/api/effective-agents.html) |
| **Ollama** | [ollama.com](https://ollama.com) | [REST API reference](https://github.com/ollama/ollama/blob/main/docs/api.md), [model library](https://ollama.com/library) |
| **Spring Boot** | [docs.spring.io/spring-boot](https://docs.spring.io/spring-boot/) | Web, configuration properties, testing |

## What this guide adds

The official documentation explains each API on its own. This guide connects them into working agents:

> - How to run and test agents **without a cloud model**
> - How to keep long conversations **inside the context window**
> - How to give an agent **durable memory**
> - How to **orchestrate** several agents safely
> - How to **unit-test** all of it deterministically
{: .beyond-docs }

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Guide outline

The guide goes from simple to complex. Each chapter has a **LangChain4j** section and a **Spring AI** section
that implement the same behaviour, so you can compare the two frameworks or just follow your favourite.

### Part 1 - [Fundamentals]({{ site.baseurl }}/fundamentals/)

| # | Chapter | You will learn |
|---|---------|----------------|
| 1 | [What is an AI agent?]({{ site.baseurl }}/fundamentals/what-is-an-agent/) | The mental model: model, prompt, tools, memory, control loop |
| 2 | [Run Ollama locally]({{ site.baseurl }}/fundamentals/ollama-setup/) | Install Ollama, pick a model, verify it from `curl` |
| 3 | [Get and run the examples]({{ site.baseurl }}/fundamentals/run-the-examples/) | Clone, build, start either project, call every endpoint |
| 4 | [Your first agent]({{ site.baseurl }}/fundamentals/first-agent/) | A basic chat agent in ~10 lines, in both frameworks |
| 5 | [Agents that act: tools]({{ site.baseurl }}/fundamentals/tools/) | Let the model call your Java code safely |

### Part 2 - [Memory and context management]({{ site.baseurl }}/memory-context/)

| # | Chapter | You will learn |
|---|---------|----------------|
| 6 | [Conversation memory]({{ site.baseurl }}/memory-context/conversation-memory/) | Per-user chat memory with a sliding window |
| 7 | [Persistent memory]({{ site.baseurl }}/memory-context/persistent-memory/) | Survive restarts with a pluggable store |
| 8 | [Managing the context window]({{ site.baseurl }}/memory-context/context-window/) | Token budgets and a **summarising memory** you can copy |
| 9 | [Long-term memory]({{ site.baseurl }}/memory-context/long-term-memory/) | Durable user facts via tools, scoped per user |

### Part 3 - [Orchestration]({{ site.baseurl }}/orchestration/)

| # | Chapter | You will learn |
|---|---------|----------------|
| 10 | [Orchestration patterns]({{ site.baseurl }}/orchestration/patterns/) | Pipeline, router, loop, and when not to use agents |
| 11 | [Multi-agent pipeline]({{ site.baseurl }}/orchestration/pipeline/) | Planner -> researcher -> writer -> reviewer |
| 12 | [Routing]({{ site.baseurl }}/orchestration/routing/) | Classify intent and dispatch to specialists |
| 13 | [Resilience]({{ site.baseurl }}/orchestration/resilience/) | Bounded loops, fallbacks and observability |

### Part 4 - [Quality and production]({{ site.baseurl }}/quality/)

| # | Chapter | You will learn |
|---|---------|----------------|
| 14 | [Testing agents]({{ site.baseurl }}/quality/testing/) | A scripted fake LLM, tool round-trips, live Ollama tests |
| 15 | [Troubleshooting]({{ site.baseurl }}/quality/troubleshooting/) | The failures you will actually hit with small local models |
| 16 | [Production checklist]({{ site.baseurl }}/quality/production-checklist/) | What to change before real users arrive |

## Prerequisites

- Java 21+ and Maven 3.9+
- 8 GB of RAM (16 GB is more comfortable) and ~3 GB of disk for the default model
- Basic Spring Boot knowledge (beans, REST controllers)
- No Python, no GPU and no API key

## Repository map

```text
examples/
  langchain4j-agents/   Spring Boot 3.5 + LangChain4j 1.0   (port 8080)
  spring-ai-agents/     Spring Boot 3.5 + Spring AI 1.0     (port 8081)
docs/                   this site (Jekyll + just-the-docs)
.github/workflows/      CI (build + test) and GitHub Pages deployment
```

Both projects expose the **same REST API**, so the `curl` commands in this guide work against either one:

| Endpoint | Chapter | Purpose |
|----------|---------|---------|
| `POST /api/basic/chat` | 4 | Stateless chat agent |
| `POST /api/tools/chat` | 5 | Order-support agent with tools |
| `POST /api/memory/chat` | 6-7 | Chat with per-session, persisted memory |
| `POST /api/context/chat` | 8-9 | Summarising memory + long-term facts |
| `POST /api/orchestrator/article` | 11 | Multi-agent article pipeline |
| `POST /api/orchestrator/chat` | 12 | Router that picks the right agent |
