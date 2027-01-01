---
title: "11. Multi-agent pipeline"
parent: "Part 3: Orchestration"
nav_order: 2
---

# 11. Multi-agent pipeline
{: .no_toc }

Goal: `POST /api/orchestrator/article`. Given a topic, four agents produce a reviewed article from a knowledge base.

## Table of contents
{: .no_toc .text-delta }

1. TOC
{:toc}

## The cast

| Agent | Input | Output | Tools |
|-------|-------|--------|-------|
| `PlannerAgent` | topic | 3-5 bullet outline | none |
| `ResearchAgent` | topic + outline | factual notes | `searchKnowledgeBase` |
| `WriterAgent` | topic, outline, notes, feedback | draft (<= 200 words) | none |
| `ReviewerAgent` | notes + draft | `Review(approved, feedback)` | none |

`KnowledgeBaseTools` is a deterministic in-memory lookup that stands in for a real RAG source or search API, so
the example works offline and is testable. Replace its body with a vector-store query for real data.

## Step 1 - The agents

### LangChain4j

Each agent is an interface. Parameters reach the prompt template through `@V`:

{% raw %}
```java
public interface WriterAgent {

    @SystemMessage("You are a technical writer. Write a short article (max 200 words) using ONLY the notes provided.")
    @UserMessage("""
            Topic: {{topic}}
            Outline:
            {{outline}}
            Notes:
            {{notes}}
            Reviewer feedback to address (may be empty):
            {{feedback}}
            """)
    String write(@V("topic") String topic, @V("outline") String outline,
                 @V("notes") String notes, @V("feedback") String feedback);
}
```
{% endraw %}

**Structured output** comes for free: return a record and LangChain4j asks the model for JSON and parses it.

```java
public record Review(boolean approved, String feedback) {}

public interface ReviewerAgent {
    @SystemMessage("""
            You are a strict reviewer. Approve only if the draft is accurate with respect to the notes,
            follows the outline and has no more than 200 words. Otherwise give actionable feedback.
            """)
    @UserMessage("Outline:\n{{outline}}\n\nNotes:\n{{notes}}\n\nDraft:\n{{draft}}")
    Review review(@V("outline") String outline, @V("notes") String notes, @V("draft") String draft);
}
```

Only the researcher gets a tool:

```java
AiServices.builder(ResearchAgent.class).chatModel(model).tools(kb).build();
```

### Spring AI

Each agent is a small `@Component` around its own `ChatClient`:

```java
@Component
public class ReviewerAgent {

    private final ChatClient client;

    public ReviewerAgent(ChatClient.Builder builder) {
        this.client = builder.defaultSystem("""
                You are a strict reviewer. Approve only if the draft is accurate with respect to the notes,
                follows the outline and has no more than 200 words. Otherwise give actionable feedback.
                """).build();
    }

    public Review review(String outline, String notes, String draft) {
        return client.prompt()
                .user("Outline:\n%s\n\nNotes:\n%s\n\nDraft:\n%s".formatted(outline, notes, draft))
                .call()
                .entity(Review.class);          // structured output
    }
}
```

The researcher gets the tool with `.defaultTools(kb)`; the other agents have none.

## Step 2 - The orchestrator

The same plain Java class in both projects (`ArticlePipeline`). Read it as the script of the whole workflow:

```java
public Result run(String topic) {
    List<Step> trace = new ArrayList<>();
    String outline = timed(trace, "planner",    () -> planner.outline(topic));
    String notes   = timed(trace, "researcher", () -> researcher.research(topic, outline));

    String feedback = "";
    String draft;
    boolean approved = false;
    int revisions = 0;
    while (true) {
        draft = timed(trace, "writer", () -> writer.write(topic, outline, notes, currentFeedback));
        Review review = safeReview(trace, outline, notes, draft);
        if (review.approved()) { approved = true; break; }
        if (revisions >= maxRevisions) break;          // bounded loop
        feedback = review.feedback() == null ? "" : review.feedback();
        revisions++;
    }
    return new Result(topic, outline, notes, draft, approved, revisions, List.copyOf(trace));
}
```

(Lambda captures of effectively-final copies are omitted for brevity; see the source.)

Points to notice:

- The **result carries a trace** (agent name, duration, output) so you can see what each step did: the cheapest form
  of observability.
- The loop is **bounded** by `app.orchestration.max-revisions` (default 2).
- The orchestrator returns `approved=false` rather than throwing when the reviewer never approves: the caller decides
  what to do with a best-effort draft.

## Step 3 - Try it

```bash
curl -s localhost:8080/api/orchestrator/article -H 'Content-Type: application/json' \
  -d '{"message":"How does memory work in AI agents?"}' | jq
```

```json
{
  "topic": "How does memory work in AI agents?",
  "outline": "- What memory is ...",
  "notes": "Chat memory keeps earlier messages ...",
  "draft": "AI agents rely on memory ...",
  "approved": true,
  "revisions": 0,
  "trace": [
    {"agent": "planner", "millis": 3100, "output": "..."},
    {"agent": "researcher", "millis": 5200, "output": "..."},
    {"agent": "writer", "millis": 6100, "output": "..."},
    {"agent": "reviewer", "millis": 2400, "output": "Review[approved=true, feedback=]"}
  ]
}
```

(Times depend on your hardware. On CPU expect 15-60 s end to end: five or more sequential model calls.)

## Step 4 - Test it deterministically

`articlePipelineRevisesUntilReviewerApproves` scripts the fake LLM by role (it recognises each agent by its system
prompt): the first review rejects with feedback, the second approves. It asserts `revisions == 1`, that the final draft
is the *second* one, that notes came from the knowledge-base tool, and that the trace has 6 steps
(plan, research, write, review, write, review).

`articlePipelineStopsAfterMaxRevisionsWhenReviewerNeverApproves` feeds the reviewer garbage instead of JSON and asserts
that the loop stops at 2 revisions with `approved=false`: see [resilience]({{ site.baseurl }}/orchestration/resilience/).

Next: [routing]({{ site.baseurl }}/orchestration/routing/).
