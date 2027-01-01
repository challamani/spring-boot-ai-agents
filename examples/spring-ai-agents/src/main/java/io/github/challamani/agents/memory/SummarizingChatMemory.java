package io.github.challamani.agents.memory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * Step 5: a window memory forgets. This one COMPRESSES instead: once a conversation grows past
 * {@code trigger} messages, the oldest ones are folded into a rolling summary that is returned as a
 * leading system message, and only the last {@code keepRecent} messages stay verbatim.
 * Plug it into MessageChatMemoryAdvisor exactly like MessageWindowChatMemory.
 */
public class SummarizingChatMemory implements ChatMemory {

    private static class State {
        String summary = "";
        final List<Message> recent = new ArrayList<>();
    }

    private final int trigger;
    private final int keepRecent;
    private final BiFunction<String, List<Message>, String> summarizer;
    private final Map<String, State> conversations = new ConcurrentHashMap<>();

    /** @param summarizer (previousSummary, evictedMessages) -> newSummary */
    public SummarizingChatMemory(int trigger, int keepRecent, BiFunction<String, List<Message>, String> summarizer) {
        if (keepRecent < 1 || trigger <= keepRecent) {
            throw new IllegalArgumentException("trigger must be greater than keepRecent, and keepRecent >= 1");
        }
        this.trigger = trigger;
        this.keepRecent = keepRecent;
        this.summarizer = summarizer;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        State s = conversations.computeIfAbsent(conversationId, id -> new State());
        synchronized (s) {
            // System messages are re-sent by the ChatClient on every call; never store them.
            messages.stream().filter(m -> m.getMessageType() != MessageType.SYSTEM).forEach(s.recent::add);
            if (s.recent.size() > trigger) {
                List<Message> head = s.recent.subList(0, s.recent.size() - keepRecent);
                List<Message> evicted = List.copyOf(head);
                String replacement = summarizer.apply(s.summary, evicted);
                head.clear();
                s.summary = replacement;
            }
        }
    }

    @Override
    public List<Message> get(String conversationId) {
        State s = conversations.get(conversationId);
        if (s == null) {
            return List.of();
        }
        synchronized (s) {
            List<Message> result = new ArrayList<>();
            if (!s.summary.isBlank()) {
                result.add(new SystemMessage("Summary of the earlier conversation (trust it as context):\n" + s.summary));
            }
            result.addAll(s.recent);
            return result;
        }
    }

    @Override
    public void clear(String conversationId) {
        conversations.remove(conversationId);
    }

    public String summary(String conversationId) {
        State s = conversations.get(conversationId);
        return s == null ? "" : s.summary;
    }

    /** Renders messages as plain text for the summariser prompt. */
    public static String render(List<Message> messages) {
        StringBuilder sb = new StringBuilder();
        for (Message m : messages) {
            switch (m) {
                case UserMessage u -> sb.append("User: ").append(u.getText()).append('\n');
                case AssistantMessage a -> sb.append("Assistant: ").append(a.getText()).append('\n');
                default -> { }
            }
        }
        return sb.toString();
    }
}
