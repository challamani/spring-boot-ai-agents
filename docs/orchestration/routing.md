---
title: "12. Routing"
parent: "Part 3: Orchestration"
nav_order: 3
---

# 12. Routing
{: .no_toc }

Goal: `POST /api/orchestrator/chat` accepts any message and sends it to the right specialist.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Design

```java
public enum Intent { ORDER_SUPPORT, ARTICLE, SMALL_TALK }
```

1. **Classify** with a short, focused agent that answers with one word.
2. **Dispatch** with a Java `switch`: the compiler tells you when you add an intent and forget a branch.
3. **Fall back** to the safest specialist when classification fails.

```java
public Routed handle(String message) {
    Intent intent = classify(message);
    String reply = switch (intent) {
        case ORDER_SUPPORT -> support.chat(message);
        case ARTICLE       -> articles.run(message).draft();
        case SMALL_TALK    -> smallTalk.chat(message);
    };
    return new Routed(intent, reply);
}
```

## The classifier

### LangChain4j: return an enum

LangChain4j maps the model's answer onto the enum for you:

{% raw %}
```java
public interface RouterAgent {

    @SystemMessage("""
            Classify the user message into exactly one intent:
            ORDER_SUPPORT - questions about orders, shipping, delivery.
            ARTICLE - requests to write or explain a topic as an article.
            SMALL_TALK - anything else.
            """)
    @UserMessage("{{it}}")
    Intent classify(String message);
}
```
{% endraw %}

### Spring AI: parse the text yourself

Small models often answer `"ORDER_SUPPORT."` or `"Intent: ORDER_SUPPORT"`. A tolerant parser is more robust than a
strict JSON/enum converter:

```java
public Intent classify(String message) {
    String answer = client.prompt().user(message).call().content();
    String normalized = answer == null ? "" : answer.trim().toUpperCase();
    for (Intent intent : Intent.values()) {
        if (normalized.contains(intent.name())) return intent;
    }
    return Intent.SMALL_TALK;
}
```

## The fallback

```java
private Intent classify(String message) {
    try {
        Intent intent = router.classify(message);
        return intent == null ? Intent.SMALL_TALK : intent;
    } catch (RuntimeException e) {
        return Intent.SMALL_TALK;     // plain answer: no tools, no side effects
    }
}
```

> - **Fail to the least-privileged route.** If the router is unsure, send the request to the agent that cannot do
>   anything harmful (no tools).
> - Never default to the agent with write tools.
{: .beyond-docs }

## Try it

```bash
curl -s localhost:8080/api/orchestrator/chat -H 'Content-Type: application/json' \
  -d '{"message":"Where is my order ORD-1002?"}'
# {"intent":"ORDER_SUPPORT","reply":"Order ORD-1002 (USB-C dock) is still processing ..."}

curl -s localhost:8080/api/orchestrator/chat -H 'Content-Type: application/json' \
  -d '{"message":"Good morning!"}'
# {"intent":"SMALL_TALK","reply":"Good morning! How can I help?"}
```

## Tests

- `routerSendsOrderQuestionsToTheSupportAgent`: classifier says `ORDER_SUPPORT`, and the support agent's tool really runs.
- `routerFallsBackToSmallTalkWhenClassificationIsGarbage`: classifier says `banana`, so the request gets the `SMALL_TALK` route.

## Improving routing accuracy

- Add 2-3 **examples per intent** in the system prompt (few-shot).
- Use a **larger model only for the router** if misroutes are costly; it is a single short call.
- Log `(message, intent)` and review misroutes: they become your regression tests.
- For many intents, route in two stages (domain, then action) to keep each prompt short.

Next: [resilience]({{ site.baseurl }}/orchestration/resilience/).
