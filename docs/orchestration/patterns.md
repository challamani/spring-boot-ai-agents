---
title: "10. Orchestration patterns"
parent: "Part 3: Orchestration"
nav_order: 1
---

# 10. Orchestration patterns
{: .no_toc }

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Why split one agent into many

| Problem with one big agent | How splitting helps |
|---------------------------|---------------------|
| Long system prompt with conflicting rules | Each agent has a short, focused prompt |
| 10+ tools: the model picks the wrong one | Each agent sees only the 1-3 tools it needs |
| Hard to test: "it sometimes does X" | Each step has inputs and outputs you can assert |
| One model for everything | Cheap model for routing, stronger one for writing |
| Unbounded loops | Your code owns the loop and its limits |

## The four patterns used in this guide

### 1. Pipeline (sequential)

Output of step *n* is input of step *n+1*. Deterministic order, easy to trace.

```text
planner -> researcher -> writer
```

### 2. Evaluator-optimizer loop

A producer and a critic iterate until the critic approves **or a limit is hit**.

```text
writer -> reviewer --approved--> done
   ^          |
   +-feedback-+   (max N revisions)
```

### 3. Router

A cheap classifier picks which specialist handles the request.

```text
router -> { support | article | small talk }
```

### 4. Agent-as-a-tool / agent-calls-agent

One agent uses another as a component. The summariser in
[chapter 8]({{ site.baseurl }}/memory-context/context-window/) is this: the memory calls a tiny agent.

## Who controls the flow?

> - Some tutorials let an LLM "supervisor" decide which agent runs next.
> - That is flexible, but harder to test, adds a model call per decision, and is less reliable with 3B-8B models.
> - **Default to code-controlled orchestration**: an ordinary Java class with `if` / `while`.
> - Hand control to an LLM only when the path truly cannot be known in advance.
{: .beyond-docs }

| | Code-controlled (this guide) | LLM-controlled |
|---|---|---|
| Predictability | High | Low |
| Testability | Unit-testable | Needs evals |
| Cost / latency | Minimal extra calls | One extra call per decision |
| Flexibility | You must anticipate paths | Handles open-ended tasks |

## Data passing: be explicit

Agents do not share hidden state. The orchestrator passes **strings or records** between them:

```java
String outline = planner.outline(topic);
String notes   = researcher.research(topic, outline);
String draft   = writer.write(topic, outline, notes, feedback);
Review review  = reviewer.review(notes, draft);
```

Explicit hand-offs make every step visible in logs and tests, and keep each prompt small, because an agent receives
only what it needs rather than the entire history.

## Where do LangChain4j and Spring AI help?

Both offer higher-level abstractions (LangChain4j's agentic module, and Spring AI's
[Building effective agents](https://docs.spring.io/spring-ai/reference/api/effective-agents.html) guide). They are
useful once you understand the patterns; the examples here intentionally use only the basics (`AiServices` /
`ChatClient`) plus plain Java, so the same code works on the stable 1.0 releases and you can read every line.
