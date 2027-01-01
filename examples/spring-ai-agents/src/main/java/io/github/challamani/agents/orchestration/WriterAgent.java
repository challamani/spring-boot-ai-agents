package io.github.challamani.agents.orchestration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

@Component
public class WriterAgent {

    private final ChatClient client;

    public WriterAgent(ChatClient.Builder builder) {
        this.client = builder
                .defaultSystem("You are a technical writer. Write a short article (max 200 words) using ONLY the notes provided.")
                .build();
    }

    public String write(String topic, String outline, String notes, String feedback) {
        return client.prompt()
                .user("""
                        Topic: %s
                        Outline:
                        %s
                        Notes:
                        %s
                        Reviewer feedback to address (may be empty):
                        %s
                        """.formatted(topic, outline, notes, feedback))
                .call()
                .content();
    }
}
