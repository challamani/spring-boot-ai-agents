---
title: "2. Run Ollama locally"
parent: "Part 1: Fundamentals"
nav_order: 2
---

# 2. Run Ollama locally
{: .no_toc }

[Ollama](https://ollama.com) runs open-weight models on your machine and exposes an HTTP API on
`http://localhost:11434`. Both frameworks have a first-class Ollama client.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Step 1 - Install

| OS | Command |
|----|---------|
| macOS / Windows | Download the installer from [ollama.com/download](https://ollama.com/download) |
| Linux | `curl -fsSL https://ollama.com/install.sh \| sh` |
| Docker (CPU) | `docker run -d --name ollama -p 11434:11434 -v ollama:/root/.ollama ollama/ollama` |

## Step 2 - Pull a model that supports tools

Tool calling only works with models trained for it. The examples default to **`llama3.2`** (3B parameters, about
2 GB, tool-capable, fine on a laptop CPU).

```bash
ollama pull llama3.2
# Docker users: docker exec -it ollama ollama pull llama3.2
```

| Model | Size | Notes |
|-------|------|-------|
| `llama3.2` (default) | ~2 GB | Good balance, supports tools |
| `qwen2.5:7b` | ~4.7 GB | Noticeably better at tools and JSON, needs ~8 GB RAM |
| `llama3.1:8b` | ~4.9 GB | Strong general model with tools |

{: .warning }
Models without tool support (for example `gemma`, `phi3`) fail with an error like
`does not support tools` as soon as an agent registers a tool. If you see it, change the model.

## Step 3 - Verify it works before touching Java

```bash
curl http://localhost:11434/api/tags          # lists installed models

curl http://localhost:11434/api/chat -d '{
  "model": "llama3.2",
  "stream": false,
  "messages": [{"role": "user", "content": "Say hello in five words."}]
}'
```

If the second command returns JSON with a `message.content`, the LLM side is done. If it hangs the first time,
that is the model loading into memory: wait 10-60 seconds.

## Step 4 - Point the examples at it

Both projects read two environment variables, so you never edit code to switch models:

| Variable | Default | Purpose |
|----------|---------|---------|
| `OLLAMA_BASE_URL` | `http://localhost:11434` | Where Ollama listens |
| `OLLAMA_MODEL` | `llama3.2` | Model name as shown by `ollama list` |

```bash
export OLLAMA_MODEL=qwen2.5:7b
```

{: .tip }
Running Ollama on another machine or in a container? Set `OLLAMA_BASE_URL=http://<host>:11434`. Inside a dev
container, the host is usually reachable as `http://host.docker.internal:11434`.
