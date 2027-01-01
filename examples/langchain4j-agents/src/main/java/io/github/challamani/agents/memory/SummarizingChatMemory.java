package io.github.challamani.agents.memory;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.memory.ChatMemory;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/**
 * Step 5: a window memory forgets. This one COMPRESSES instead: once the history grows past
 * {@code trigger} messages, the oldest ones are folded into a rolling summary that is appended
 * to the system message, with {@code keepRecent} as the target number kept verbatim.
 */
public class SummarizingChatMemory implements ChatMemory {

    private final Object id;
    private final int trigger;
    private final int keepRecent;
    private final BiFunction<String, List<ChatMessage>, String> summarizer;

    private SystemMessage system;
    private String summary = "";
    private final List<ChatMessage> recent = new ArrayList<>();

    /** @param summarizer (previousSummary, evictedMessages) -> newSummary */
    public SummarizingChatMemory(
            Object id, int trigger, int keepRecent, BiFunction<String, List<ChatMessage>, String> summarizer) {
        if (keepRecent < 1 || trigger <= keepRecent) {
            throw new IllegalArgumentException("trigger must be greater than keepRecent, and keepRecent >= 1");
        }
        this.id = id;
        this.trigger = trigger;
        this.keepRecent = keepRecent;
        this.summarizer = summarizer;
    }

    @Override
    public Object id() {
        return id;
    }

    @Override
    public synchronized void add(ChatMessage message) {
        if (message instanceof SystemMessage sm) {
            system = sm; // AiServices re-sends it on every call: keep only the latest one
            return;
        }
        recent.add(message);
        if (recent.size() > trigger) {
            compact();
        }
    }

    private void compact() {
        int cut = recent.size() - keepRecent;
        if (recent.get(cut) instanceof ToolExecutionResultMessage) {
            int afterResults = cut;
            while (afterResults < recent.size()
                    && recent.get(afterResults) instanceof ToolExecutionResultMessage) {
                afterResults++;
            }
            if (afterResults < recent.size() && recent.get(afterResults) instanceof AiMessage) {
                cut = afterResults;
            } else {
                while (cut > 0 && recent.get(cut) instanceof ToolExecutionResultMessage) {
                    cut--;
                }
            }
        }
        if (cut == 0) {
            return;
        }
        List<ChatMessage> evicted = new ArrayList<>(recent.subList(0, cut));
        String replacement = summarizer.apply(summary, evicted);
        recent.subList(0, cut).clear();
        summary = replacement;
    }

    @Override
    public synchronized List<ChatMessage> messages() {
        List<ChatMessage> result = new ArrayList<>();
        String systemText = system == null ? "" : system.text();
        if (!summary.isBlank()) {
            systemText += "\n\nSummary of the earlier conversation (trust it as context):\n" + summary;
        }
        if (!systemText.isBlank()) {
            result.add(SystemMessage.from(systemText.strip()));
        }
        result.addAll(recent);
        return result;
    }

    @Override
    public synchronized void clear() {
        recent.clear();
        summary = "";
        system = null;
    }

    public synchronized String summary() {
        return summary;
    }

    /** Renders messages as plain text for the summariser prompt. */
    public static String render(List<ChatMessage> messages) {
        StringBuilder sb = new StringBuilder();
        for (ChatMessage m : messages) {
            switch (m) {
                case UserMessage u -> sb.append("User: ").append(u.singleText()).append('\n');
                case AiMessage a -> {
                    if (a.text() != null && !a.text().isBlank()) {
                        sb.append("Assistant: ").append(a.text()).append('\n');
                    }
                }
                case ToolExecutionResultMessage t ->
                    sb.append("Tool ").append(t.toolName()).append(" returned: ").append(t.text()).append('\n');
                default -> { }
            }
        }
        return sb.toString();
    }
}
