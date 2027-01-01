package io.github.challamani.agents.orchestration;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface ReviewerAgent {

    @SystemMessage("""
            You are a strict reviewer. Approve only if the draft is accurate with respect to the notes,
            follows the outline and has no more than 200 words. Otherwise give actionable feedback.
            """)
    @UserMessage("Outline:\n{{outline}}\n\nNotes:\n{{notes}}\n\nDraft:\n{{draft}}")
    Review review(@V("outline") String outline, @V("notes") String notes, @V("draft") String draft);
}
