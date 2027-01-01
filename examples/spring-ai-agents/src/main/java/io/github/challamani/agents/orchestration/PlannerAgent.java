package io.github.challamani.agents.orchestration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

@Component
public class PlannerAgent {

    private final ChatClient client;

    public PlannerAgent(ChatClient.Builder builder) {
        this.client = builder
                .defaultSystem("You are a planner. Produce a short outline (3 to 5 bullet points) for an article. Bullets only.")
                .build();
    }

    public String outline(String topic) {
        return client.prompt().user("Topic: " + topic).call().content();
    }
}
