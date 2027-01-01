package io.github.challamani.agents.memory;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Builds (and caches) one {@link ContextAgent} per session: own summarising memory + own fact tools. */
public class ContextAgentRegistry {

    public record Session(ContextAgent agent, SummarizingChatMemory memory, UserFactTools facts) {}

    private final ChatModel model;
    private final ConversationSummarizer summarizer;
    private final int trigger;
    private final int keepRecent;
    private final Map<String, Session> sessions = new ConcurrentHashMap<>();

    public ContextAgentRegistry(ChatModel model, int trigger, int keepRecent) {
        this.model = model;
        this.summarizer = AiServices.create(ConversationSummarizer.class, model);
        this.trigger = trigger;
        this.keepRecent = keepRecent;
    }

    public Session session(String sessionId) {
        return sessions.computeIfAbsent(sessionId, this::create);
    }

    private Session create(String sessionId) {
        var memory = new SummarizingChatMemory(
                sessionId,
                trigger,
                keepRecent,
                (summary, evicted) -> summarizer.summarize(summary.isBlank() ? "(none)" : summary, SummarizingChatMemory.render(evicted)));
        var facts = new UserFactTools();
        ContextAgent agent = AiServices.builder(ContextAgent.class)
                .chatModel(model)
                .chatMemory(memory)
                .tools(facts)
                .build();
        return new Session(agent, memory, facts);
    }
}
