package io.github.challamani.agents.basics;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/** Step 2: the simplest agent. ChatClient.Builder is auto-configured and already wired to Ollama. */
@Component
public class BasicAgent {

    private final ChatClient client;

    public BasicAgent(ChatClient.Builder builder) {
        this.client = builder
                .defaultSystem("You are a concise, friendly assistant. Answer in at most three sentences.")
                .build();
    }

    public String chat(String message) {
        return client.prompt().user(message).call().content();
    }
}
