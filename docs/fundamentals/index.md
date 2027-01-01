---
title: "Part 1: Fundamentals"
nav_order: 2
has_children: true
permalink: /fundamentals/
---

# Part 1: Fundamentals
{: .no_toc }

Start here if you have never built an agent. By the end of this part you will have a local LLM, two running
Spring Boot projects, a first chat agent and an agent that calls your own Java methods.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Chapters

1. [What is an AI agent?]({{ site.baseurl }}/fundamentals/what-is-an-agent/)
2. [Run Ollama locally]({{ site.baseurl }}/fundamentals/ollama-setup/)
3. [Get and run the examples]({{ site.baseurl }}/fundamentals/run-the-examples/)
4. [Your first agent]({{ site.baseurl }}/fundamentals/first-agent/)
5. [Agents that act: tools]({{ site.baseurl }}/fundamentals/tools/)

## Which framework should I pick?

You do not have to pick: every chapter shows both. If you want a rule of thumb:

| | LangChain4j | Spring AI |
|---|---|---|
| Style | Declarative: write an **interface**, the library generates the implementation (`AiServices`) | Fluent client: build a `ChatClient` and call `.prompt().user(..).call()` |
| Memory | `ChatMemory` + `ChatMemoryStore`, selected with `@MemoryId` | `ChatMemory` + `ChatMemoryRepository`, applied by an **advisor** |
| Tools | `@Tool` on methods, registered at build time | `@Tool` on methods, registered at build time **or per call** |
| Structured output | Return a record from the interface method | `.entity(MyRecord.class)` |
| Spring integration | Plain library, you write a small `@Configuration` (this guide) | Auto-configuration and starters |

{: .tip }
Spring AI can bind tools **per request** (`.tools(obj)`), which makes per-user tools trivial. In LangChain4j tools
are fixed when the service is built, so the example builds one service per session. Chapter 9 shows both.
