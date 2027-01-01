package io.github.challamani.agents.memory;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Step 4: memory in Spring AI is an ADVISOR on the ChatClient. It loads the history before the call and
 * saves the new turn after it. The conversation id is passed per call.
 */
@Component
public class MemoryAgent {

    private final ChatClient client;

    public MemoryAgent(
            ChatClient.Builder builder,
            ChatMemoryRepository repository,
            @Value("${app.memory.window-size}") int window) {
        ChatMemory memory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(repository)
                .maxMessages(window)
                .build();
        this.client = builder
                .defaultSystem("You are a helpful assistant. Use the conversation so far to answer follow-up questions.")
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build())
                .build();
    }

    public String chat(String sessionId, String message) {
        return client.prompt()
                .user(message)
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sessionId))
                .call()
                .content();
    }
}
