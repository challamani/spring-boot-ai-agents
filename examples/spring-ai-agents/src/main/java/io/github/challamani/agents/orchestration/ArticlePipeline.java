package io.github.challamani.agents.orchestration;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Step 6: the orchestrator is ordinary Java. It owns control flow (order, loop, stop conditions)
 * and passes data between agents explicitly; agents stay small and single-purpose.
 */
@Component
public class ArticlePipeline {

    public record Step(String agent, long millis, String output) {}

    public record Result(String topic, String outline, String notes, String draft, boolean approved,
                         int revisions, List<Step> trace) {}

    private final PlannerAgent planner;
    private final ResearchAgent researcher;
    private final WriterAgent writer;
    private final ReviewerAgent reviewer;
    private final int maxRevisions;

    public ArticlePipeline(PlannerAgent planner, ResearchAgent researcher, WriterAgent writer,
                           ReviewerAgent reviewer, @Value("${app.orchestration.max-revisions}") int maxRevisions) {
        this.planner = planner;
        this.researcher = researcher;
        this.writer = writer;
        this.reviewer = reviewer;
        this.maxRevisions = maxRevisions;
    }

    public Result run(String topic) {
        List<Step> trace = new ArrayList<>();
        String outline = timed(trace, "planner", () -> planner.outline(topic), s -> s);
        String notes = timed(trace, "researcher", () -> researcher.research(topic, outline), s -> s);

        String feedback = "";
        String draft;
        boolean approved = false;
        int revisions = 0;
        while (true) {
            String currentFeedback = feedback;
            draft = timed(trace, "writer", () -> writer.write(topic, outline, notes, currentFeedback), s -> s);
            String currentDraft = draft;
            Review review = safeReview(trace, outline, notes, currentDraft);
            if (review.approved()) {
                approved = true;
                break;
            }
            if (revisions >= maxRevisions) {
                break; // bounded loop: never let two LLMs argue forever
            }
            feedback = review.feedback() == null ? "" : review.feedback();
            revisions++;
        }
        return new Result(topic, outline, notes, draft, approved, revisions, List.copyOf(trace));
    }

    private Review safeReview(List<Step> trace, String outline, String notes, String draft) {
        try {
            Review r = timed(trace, "reviewer", () -> reviewer.review(outline, notes, draft), Review::toString);
            return r == null ? new Review(false, "Reviewer returned nothing; please tighten the draft.") : r;
        } catch (RuntimeException e) {
            // Small local models sometimes return malformed JSON: treat as "not approved" and keep going.
            return new Review(false, "Reviewer output could not be parsed; please tighten the draft.");
        }
    }

    private static <T> T timed(List<Step> trace, String agent, Supplier<T> call, Function<T, String> render) {
        long start = System.nanoTime();
        T out = call.get();
        trace.add(new Step(agent, Duration.ofNanos(System.nanoTime() - start).toMillis(), out == null ? "" : render.apply(out)));
        return out;
    }
}
