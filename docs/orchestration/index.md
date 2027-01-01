---
title: "Part 3: Orchestration"
nav_order: 4
has_children: true
permalink: /orchestration/
---

# Part 3: Orchestration
{: .no_toc }

One agent with many tools and a long prompt gets confused, especially with small local models. Orchestration splits
the job into **specialised agents** and puts **plain Java** in charge of who runs when.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Chapters

1. [Orchestration patterns]({{ site.baseurl }}/orchestration/patterns/)
2. [Multi-agent pipeline]({{ site.baseurl }}/orchestration/pipeline/): planner, researcher, writer, reviewer
3. [Routing]({{ site.baseurl }}/orchestration/routing/): classify and dispatch
4. [Resilience]({{ site.baseurl }}/orchestration/resilience/): bounded loops, fallbacks, observability

## What the examples add up to

```text
                        POST /api/orchestrator/chat
                                   |
                              RouterAgent  -- one cheap classification call
                 +-----------------+-------------------+
                 v                 v                   v
          ORDER_SUPPORT         ARTICLE            SMALL_TALK
           SupportAgent      ArticlePipeline        BasicAgent
           (tools)        planner -> researcher(tools)
                              -> writer <-> reviewer (max 2 revisions)
```

Everything here is built from the agents you already wrote in Parts 1 and 2.
