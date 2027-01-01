package io.github.challamani.agents.orchestration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/** Has tools (KnowledgeBaseTools). Only this agent can touch the knowledge base. */
@Component
public class ResearchAgent {

    private final ChatClient client;

    public ResearchAgent(ChatClient.Builder builder, KnowledgeBaseTools kb) {
        this.client = builder
                .defaultSystem("""
                        You are a researcher. For the outline you receive, call searchKnowledgeBase one or more times
                        and return concise factual notes based ONLY on what the tool returned.
                        """)
                .defaultTools(kb)
                .build();
    }

    public String research(String topic, String outline) {
        return client.prompt().user("Topic: %s\nOutline:\n%s".formatted(topic, outline)).call().content();
    }
}
