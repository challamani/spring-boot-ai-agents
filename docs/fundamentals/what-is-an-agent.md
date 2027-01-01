---
title: "1. What is an AI agent?"
parent: "Part 1: Fundamentals"
nav_order: 1
---

# 1. What is an AI agent?
{: .no_toc }

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## The one-paragraph definition

An **LLM** turns text into text. An **agent** is a program that wraps an LLM with four extra things so that it
can do a *job* instead of just answering once:

| Ingredient | What it is | Where you see it in this repo |
|------------|-----------|-------------------------------|
| **Instructions** | A system prompt that defines role, tone and rules | `BasicAgent`, `SupportAgent` |
| **Tools** | Java methods the model may ask you to run | `OrderTools`, `KnowledgeBaseTools` |
| **Memory** | The history (and facts) the agent carries between calls | `MemoryAgent`, `ContextAgent` |
| **Control flow** | Code that decides *what runs next* | `ArticlePipeline`, `AgentRouter` |

## The agent loop

Every tool-using agent runs the same loop. You never write it yourself, because both frameworks run it inside the
model call, but you must know it to debug agents:

```text
user message
   |
   v
[ build prompt = system + memory + user message + tool descriptions ]
   |
   v
 LLM  ---- answer text ------------------------------> return to caller
   |
   +--- "please call orderStatus(ORD-1001)" (tool request)
            |
            v
      your Java method runs
            |
            v
      tool result is appended to the prompt  --> back to the LLM
```

Three consequences worth remembering:

1. **One user message can cause several model calls** (one per tool round-trip). Latency and token use multiply.
2. **The model never executes anything.** It only *asks*. Your code runs the method, so your code is responsible
   for validation and permissions.
3. **Everything the model knows for a call is in its prompt.** For this introductory mental model, conversational
   memory is earlier messages sent again with each call. Larger systems can also retrieve external documents or
   structured facts (for example, with RAG or a database) and add them to the prompt. In either case, the model only
   sees the context provided for that call, which is why
   [context window management]({{ site.baseurl }}/memory-context/context-window/) matters.

## Workflows vs. agents

{: .note }
In practice, most useful "agents" are **workflows**: fixed Java control flow that calls an LLM at specific steps.
Fully autonomous loops where the model decides every next step are flexible but unpredictable, especially with
small local models. This guide builds the predictable kind first (chapters 4-9) and shows how to compose
several of them in [Part 3]({{ site.baseurl }}/orchestration/).

## What you will build

| Stage | Agent | Capability |
|-------|-------|-----------|
| Basic | `BasicAgent` | Stateless Q&A |
| Tools | `SupportAgent` | Looks up orders through Java methods |
| Memory | `MemoryAgent` | Remembers the conversation per user, survives restarts |
| Context | `ContextAgent` | Compresses old turns, stores durable facts |
| Orchestration | `ArticlePipeline`, `AgentRouter` | Several agents cooperating, with retries and routing |
