---
title: "5. Agents that act: tools"
parent: "Part 1: Fundamentals"
nav_order: 5
---

# 5. Agents that act: tools
{: .no_toc }

Goal: `POST /api/tools/chat`, an order-support agent that answers from **real data** by calling Java methods.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## Step 1 - Write the tools

A tool is a Spring bean with annotated methods. The annotation text is the only documentation the model sees, so
treat it as an API contract.

### LangChain4j

```java
@Component
public class OrderTools {

    @Tool("Returns status and delivery estimate of one order. Order ids look like ORD-1001.")
    public String orderStatus(@P("The order id, e.g. ORD-1001") String orderId) {
        Order order = orders.get(orderId == null ? "" : orderId.trim().toUpperCase());
        if (order == null) {
            return "No order found with id '" + orderId + "'. Ask the customer to double check the id.";
        }
        return "Order %s (%s): status=%s, delivery estimate=%s"
                .formatted(order.id(), order.item(), order.status(), order.eta());
    }
    // listOrders(), currentTime() ...
}
```

### Spring AI

Same class, different annotations (`org.springframework.ai.tool.annotation`):

```java
@Tool(description = "Returns status and delivery estimate of one order. Order ids look like ORD-1001.")
public String orderStatus(@ToolParam(description = "The order id, e.g. ORD-1001") String orderId) { ... }
```

## Step 2 - Register the tools on the agent

### LangChain4j

```java
public interface SupportAgent {
    @SystemMessage("""
            You are an order-support agent. Use the provided tools to look up real data.
            Never invent order ids, statuses or dates. If a tool reports an error, explain it briefly.
            """)
    String chat(String message);
}

@Bean
SupportAgent supportAgent(ChatModel model, OrderTools tools) {
    return AiServices.builder(SupportAgent.class).chatModel(model).tools(tools).build();
}
```

### Spring AI

```java
this.client = builder
        .defaultSystem("You are an order-support agent. Use the provided tools ...")
        .defaultTools(tools)          // or .tools(tools) on a single call
        .build();
```

## Step 3 - Try it

```bash
curl -s localhost:8080/api/tools/chat -H 'Content-Type: application/json' \
  -d '{"message":"Where is order ORD-1001 and when will it arrive?"}'
```

Expected shape: *"Order ORD-1001 (Mechanical keyboard) has shipped and should arrive in 2 days."* Then ask about
an order that does not exist (`ORD-9999`) and watch the agent relay the tool's error message instead of guessing.

## What happened on the wire

```text
1. prompt  -> LLM : system + "Where is ORD-1001?" + tool schemas
2. LLM     -> you : tool request orderStatus({"orderId":"ORD-1001"})
3. you run OrderTools.orderStatus("ORD-1001")
4. prompt  -> LLM : ... + tool result "Order ORD-1001 (...): status=SHIPPED ..."
5. LLM     -> you : final natural-language answer
```

Two model calls for one user message. The test `toolAgentCallsJavaMethodAndFeedsResultBackToTheModel` asserts
exactly this (`llm.requests` has size 2).

{: .beyond-docs }
**Designing tools that small models can use.** The rules below are not in either framework's reference docs,
but they decide whether a 3B model succeeds.

## Tool design rules

1. **Few tools, clear names.** 3-7 tools per agent. Every extra tool dilutes the model's choice. Split by agent (the
   research agent in chapter 11 is the only one with the knowledge-base tool).
2. **Describe *when* to use it**, not only what it does ("Use it for any question about 'today' or 'now'").
3. **Primitive parameters.** Strings and numbers work best; avoid nested objects for small models.
4. **Return sentences or short lists, not raw DTO dumps.** Tokens cost time, and the model has to read them.
5. **Return errors as text** (`"No order found ..."`). If you throw, the framework turns it into an error message
   that is often less helpful to the model than one you wrote. Include what the model should do next.
6. **Normalise input** (`trim().toUpperCase()`): models produce `ord-1001`, `ORD 1001`, ...
7. **Never let the model choose identity.** If a tool acts on "the current user", bind the user in code (see
   [long-term memory]({{ site.baseurl }}/memory-context/long-term-memory/)), never as a model-supplied argument.
8. **Read-only first.** A tool that mutates state (refunds, emails) needs authorisation checks and ideally a
   confirmation step outside the LLM, because the model can be talked into calling it.

## Checkpoint

- The agent answers from tool data, and the model never touched your data directly.
- You can explain the two-call flow and why tools must be safe by construction.

Next: [conversation memory]({{ site.baseurl }}/memory-context/conversation-memory/).
