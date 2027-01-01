---
title: "16. Production checklist"
parent: "Part 4: Quality and production"
nav_order: 3
---

# 16. Production checklist
{: .no_toc }

The examples optimise for clarity. Before real users arrive, work through this list.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Security

- [ ] **Authenticate** every endpoint and derive the conversation id from the authenticated user, not from a client-supplied value.
- [ ] **Treat model output as untrusted input.** Validate tool arguments; never build SQL/shell commands from them.
- [ ] **Least privilege tools.** Read-only by default; require confirmation outside the LLM for anything destructive.
- [ ] **Prompt injection:** content fetched by tools (web pages, emails, documents) can contain instructions. Do not
      give an agent that reads untrusted content any dangerous tool.
- [ ] Sanitise ids used in file names, keys or queries (the file stores show how).
- [ ] Keep secrets out of prompts and logs.

## Reliability

- [ ] Timeouts on the model client and at the gateway; **bounded** retries and loops.
- [ ] Map model failures to `503`, not `500` with a stack trace (see [resilience]({{ site.baseurl }}/orchestration/resilience/)).
- [ ] Rate-limit per user: one request can trigger many model calls.
- [ ] Health check that pings Ollama (`/api/tags`).
- [ ] Long workflows (pipelines) run asynchronously.

## State

- [ ] Replace file stores with JDBC/Redis; add TTL/retention.
- [ ] Persist summaries with the messages; bound growth per user.
- [ ] Persist long-term facts in a table; provide "forget me".
- [ ] Decide what is personal data and how it is deleted.

## Model operations

- [ ] Pin the model tag (`qwen2.5:7b`, not `latest`) so behaviour does not change under you.
- [ ] Set `num_ctx` explicitly and size memory for it.
- [ ] Keep the model loaded (`OLLAMA_KEEP_ALIVE`) to avoid cold-start latency.
- [ ] GPU or enough RAM; run Ollama as its own service, not in the app's process.
- [ ] Re-run the live tests after any model, prompt or framework upgrade.

## Quality

- [ ] Keep the scripted tests for logic; add a small **eval set** of real prompts with expected properties.
- [ ] Log the orchestration trace (step, duration, outcome) with a correlation id.
- [ ] Redact user data in prompt logs.

## Hosting this guide yourself

The documentation site is plain Jekyll in `docs/`, deployed by `.github/workflows/pages.yml` on every push to `main` that
touches `docs/`. In the repository: **Settings -> Pages -> Build and deployment -> Source: GitHub Actions**. The site is
then served from `https://<your-user>.github.io/<repo>/` (this one: `https://challamani.github.io/spring-boot-ai-agents/`).
To use a custom domain, add it under **Settings -> Pages -> Custom domain** and create a `docs/CNAME` file containing the
domain; update `url` and `baseurl` in `docs/_config.yml` to match.
