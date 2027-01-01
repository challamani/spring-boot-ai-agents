package io.github.challamani.agents.tools;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

@Component
public class SupportAgent {

    private final ChatClient client;

    public SupportAgent(ChatClient.Builder builder, OrderTools tools) {
        this.client = builder
                .defaultSystem("""
                        You are an order-support agent. Use the provided tools to look up real data.
                        Never invent order ids, statuses or dates. If a tool reports an error, explain it briefly.
                        """)
                .defaultTools(tools)
                .build();
    }

    public String chat(String message) {
        return client.prompt().user(message).call().content();
    }
}
