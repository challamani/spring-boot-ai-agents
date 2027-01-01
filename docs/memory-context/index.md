---
title: "Part 2: Memory and context"
nav_order: 3
has_children: true
permalink: /memory-context/
---

# Part 2: Memory and context management
{: .no_toc }

An LLM is stateless. "Memory" is a technique: **you** store earlier messages and send them again with every call.
This part starts with the simplest technique and progressively adds the ones you need for long-running agents.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Chapters

1. [Conversation memory]({{ site.baseurl }}/memory-context/conversation-memory/): sliding window per user
2. [Persistent memory]({{ site.baseurl }}/memory-context/persistent-memory/): survive restarts
3. [Managing the context window]({{ site.baseurl }}/memory-context/context-window/): budgets and summarising memory
4. [Long-term memory]({{ site.baseurl }}/memory-context/long-term-memory/): durable facts through tools

## The memory ladder

| Technique | Remembers | Cost | Fails when | Chapter |
|-----------|-----------|------|------------|---------|
| None | Nothing | Lowest | User says "and what about the second one?" | 4 |
| **Sliding window** | Last *N* messages | Bounded | Important facts scroll out | 6 |
| **Persistent window** | Same, across restarts/instances | Bounded + I/O | Same as above | 7 |
| **Summarising memory** | Gist of everything + last few verbatim | Extra LLM call on compaction | Summary drops a detail | 8 |
| **Long-term facts** | Explicit facts, forever | A tool call per read/write | Model forgets to store/recall | 9 |

> - Both frameworks ship a **window memory** and pluggable stores.
> - Neither ships a built-in **summarising memory** in the 1.0.x releases used here. Chapter 8 implements one.
> - Chapter 9 adds **durable facts** the model reads and writes through tools, scoped per user. (Spring AI's
>   `VectorStoreChatMemoryAdvisor` is a different, vector-based approach.)
> - Each is implemented and tested for both frameworks.
{: .beyond-docs }
