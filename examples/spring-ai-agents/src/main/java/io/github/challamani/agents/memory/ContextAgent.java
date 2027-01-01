package io.github.challamani.agents.memory;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Summarising conversation memory + per-user long-term facts, both behind one {@code chat} method. */
@Component
public class ContextAgent {

    private final ChatClient client;
    private final ChatClient summarizerClient;
    private final SummarizingChatMemory memory;
    private final Map<String, UserFactTools> factsByUser = new ConcurrentHashMap<>();

    public ContextAgent(
            ChatClient.Builder builder,
            @Value("${app.memory.summary-trigger}") int trigger,
            @Value("${app.memory.summary-keep-recent}") int keepRecent) {
        // A second, single-purpose agent. Agents can call agents.
        this.summarizerClient = builder.clone()
                .defaultSystem("""
                        You maintain a rolling summary of a conversation. Keep names, preferences, numbers,
                        decisions and open questions. Drop small talk. Reply with the summary only, max 120 words.
                        """)
                .build();
        this.memory = new SummarizingChatMemory(trigger, keepRecent, this::summarize);
        this.client = builder
                .defaultSystem("""
                        You are a personal assistant with two kinds of memory.
                        1) The conversation history (older parts may be condensed into a summary).
                        2) Durable facts, accessible ONLY through the tools rememberFact and recallFacts.
                        When the user tells you something worth keeping across sessions, call rememberFact.
                        When asked about the user personally, call recallFacts before answering.
                        """)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(memory).build())
                .build();
    }

    public String chat(String sessionId, String message) {
        return client.prompt()
                .user(message)
                .tools(facts(sessionId)) // tools bound per call = per user
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sessionId))
                .call()
                .content();
    }

    public UserFactTools facts(String sessionId) {
        return factsByUser.computeIfAbsent(sessionId, id -> new UserFactTools());
    }

    public SummarizingChatMemory memory() {
        return memory;
    }

    private String summarize(String previous, java.util.List<org.springframework.ai.chat.messages.Message> evicted) {
        return summarizerClient.prompt()
                .user("""
                        Existing summary:
                        %s

                        New messages to fold in:
                        %s
                        """.formatted(previous.isBlank() ? "(none)" : previous, SummarizingChatMemory.render(evicted)))
                .call()
                .content();
    }
}
