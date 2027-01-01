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

{: .beyond-docs }
Both frameworks ship the window memory (and JDBC/Redis/... stores). Neither ships a summarising memory or shows how to
combine short-term memory with durable facts. Chapters 8 and 9 implement both, with tests, for each framework.
