package io.github.challamani.agents.orchestration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

@Component
public class ReviewerAgent {

    private final ChatClient client;

    public ReviewerAgent(ChatClient.Builder builder) {
        this.client = builder
                .defaultSystem("""
                        You are a strict reviewer. Approve only if the draft is accurate with respect to the notes,
                        follows the outline and has no more than 200 words. Otherwise give actionable feedback.
                        """)
                .build();
    }

    public Review review(String outline, String notes, String draft) {
        return client.prompt()
                .user("Outline:\n%s\n\nNotes:\n%s\n\nDraft:\n%s".formatted(outline, notes, draft))
                .call()
                .entity(Review.class);
    }
}
