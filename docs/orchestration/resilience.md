---
title: "13. Resilience"
parent: "Part 3: Orchestration"
nav_order: 4
---

# 13. Resilience and observability
{: .no_toc }

Local models are slower and less reliable than hosted ones. Assume every agent call can time out, return malformed
output, or loop. Orchestration code is where you handle that.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Failure modes and the example's answer

| Failure | Symptom | Handling in the examples |
|---------|---------|--------------------------|
| Reviewer never approves | Infinite writer/reviewer loop | `max-revisions` bound, returns `approved=false` |
| Malformed structured output | Parse exception from `Review` | Caught in `safeReview`, treated as "not approved" with generic feedback |
| Router returns junk | Unknown / null intent | Falls back to `SMALL_TALK` |
| Tool gets a bad argument | `No order found...` | The tool *returns* a corrective message, the model retries |
| Model not loaded / slow | HTTP timeout | Generous `timeout-seconds`; surface a clear error to the client |
| Ollama down | Connection refused | Recipe below (not included in the example code) |

## Bounded loops

```java
if (revisions >= maxRevisions) break;   // never let two LLMs argue forever
```

Always bound *any* loop that contains a model call: revisions, tool round-trips, retries. Otherwise one confused
prompt can burn minutes of CPU.

## Defensive parsing

```java
private Review safeReview(List<Step> trace, String outline, String notes, String draft) {
    try {
        Review r = timed(trace, "reviewer", () -> reviewer.review(outline, notes, draft), Review::toString);
        return r == null ? new Review(false, "Reviewer returned nothing; please tighten the draft.") : r;
    } catch (RuntimeException e) {
        // Small local models sometimes return malformed JSON: treat as "not approved" and keep going.
        return new Review(false, "Reviewer output could not be parsed; please tighten the draft.");
    }
}
```

> - Decide **per step** whether a failure means skip, retry, fallback or abort.
> - A reviewer failure should not fail the whole article; a planner failure probably should.
> - Encode that decision explicitly instead of letting exceptions bubble up.
{: .beyond-docs }

## Handling "Ollama is down"

Without handling, a connection failure becomes a `500` with a stack trace. Add one `@RestControllerAdvice` to turn
model failures into a clean `503`:

```java
@RestControllerAdvice
class ModelFailureAdvice {

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, String>> modelUnavailable(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "The language model is unavailable. Is Ollama running?"));
    }
}
```

Narrow the exception types in real code (for Spring AI, Spring's `ResourceAccessException` signals a connection
failure; for LangChain4j, catch the exceptions thrown by its Ollama client) so genuine bugs are not masked.

## Observability: the trace

`ArticlePipeline.Result.trace` records agent, duration and output of every step. It answers the questions you will
have most: *which step was slow? what did the writer actually receive? why was the draft rejected?* Return it in
development, log it in production, and send it to your tracing system when you have one.

To see the raw prompts, turn on framework debug logs:

```yaml
logging.level.dev.langchain4j: DEBUG       # LangChain4j
logging.level.org.springframework.ai: DEBUG # Spring AI
```

{: .warning }
Prompts contain user data. Never enable prompt logging in production without redaction.

## Latency expectations on CPU

| Flow | Model calls | Typical time (3B model, laptop CPU) |
|------|-------------|--------------------------------------|
| Basic chat | 1 | 2-10 s |
| Tool call | 2 | 5-20 s |
| Article, approved first time | 5 (the researcher needs two: tool request, then answer) | 25-70 s |
| Article with 2 revisions | 9 | 1-3 min |

Raise HTTP client and gateway timeouts accordingly, or make long workflows asynchronous (return `202` and poll).
