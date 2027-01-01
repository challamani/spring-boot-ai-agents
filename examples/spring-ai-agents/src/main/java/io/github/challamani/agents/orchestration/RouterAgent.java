package io.github.challamani.agents.orchestration;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/** Routing = one cheap classification call. We parse plain text ourselves: more robust with small models. */
@Component
public class RouterAgent {

    private final ChatClient client;

    public RouterAgent(ChatClient.Builder builder) {
        this.client = builder
                .defaultSystem("""
                        Classify the user message into exactly one intent and answer with that word only:
                        ORDER_SUPPORT - questions about orders, shipping, delivery.
                        ARTICLE - requests to write or explain a topic as an article.
                        SMALL_TALK - anything else.
                        """)
                .build();
    }

    public Intent classify(String message) {
        String answer = client.prompt().user(message).call().content();
        String normalized = answer == null ? "" : answer.trim().toUpperCase();
        for (Intent intent : Intent.values()) {
            if (normalized.contains(intent.name())) {
                return intent;
            }
        }
        return Intent.SMALL_TALK;
    }
}
