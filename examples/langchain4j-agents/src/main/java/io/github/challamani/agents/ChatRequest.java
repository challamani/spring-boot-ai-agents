package io.github.challamani.agents;

/** Shared request body for every chat endpoint. {@code sessionId} is ignored where memory is not used. */
public record ChatRequest(String sessionId, String message) {

    public ChatRequest {
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message must not be blank");
        }
    }
}
