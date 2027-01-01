# Building AI Agents with Spring Boot

A step-by-step how-to guide, with runnable Java examples, for building AI agents in Spring Boot using
**LangChain4j** and **Spring AI**, tested against a **local Ollama** model.

📖 **Read the guide:** https://challamani.github.io/spring-boot-ai-agents/

It goes from basics (first agent, tools) to memory and context management (windows, persistence, summarisation,
long-term facts) and orchestration (routing, pipelines, evaluator loops), then testing and production.

## Repository layout

| Path | Contents |
|------|----------|
| `examples/langchain4j-agents` | LangChain4j 1.0.1 + Spring Boot, port 8080 |
| `examples/spring-ai-agents` | Spring AI 1.0.3 + Spring Boot, port 8081 |
| `docs/` | Jekyll (just-the-docs) source of the guide |
| `.github/workflows/` | `ci.yml` (build and test), `pages.yml` (publish the guide) |

Both projects expose the same REST API, so you can compare frameworks side by side.

## Quick start

```bash
ollama pull llama3.2             # any tool-capable model
cd examples/langchain4j-agents   # or examples/spring-ai-agents (port 8081)
mvn spring-boot:run
curl -s localhost:8080/api/basic/chat -H 'Content-Type: application/json' -d '{"message":"Hello"}'
```

Requires JDK 21+, Maven 3.9+, and Ollama at `http://localhost:11434` (override with `OLLAMA_BASE_URL`, `OLLAMA_MODEL`).

## Tests

```bash
mvn test          # deterministic, scripted fake model, no Ollama needed
mvn test -Plive   # optional smoke tests against a real Ollama (skipped if unreachable)
```

## Publishing the guide

In the repository: **Settings → Pages → Source: GitHub Actions**. Every push to `main` touching `docs/` redeploys
the site. Preview locally: `cd docs && bundle install && bundle exec jekyll serve`.

## License

MIT
