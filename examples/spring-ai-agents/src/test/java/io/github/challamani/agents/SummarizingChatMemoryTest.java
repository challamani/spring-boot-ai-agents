package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.challamani.agents.memory.SummarizingChatMemory;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

class SummarizingChatMemoryTest {

    private final List<List<Message>> evictedBatches = new ArrayList<>();

    private SummarizingChatMemory memory(int trigger, int keep) {
        return new SummarizingChatMemory(trigger, keep, (summary, evicted) -> {
            evictedBatches.add(evicted);
            return summary + "[" + evicted.size() + "]";
        });
    }

    @Test
    void keepsEverythingBelowTrigger() {
        var m = memory(4, 2);
        m.add("c", List.of(new UserMessage("a"), new AssistantMessage("b")));
        assertThat(m.get("c")).hasSize(2);
        assertThat(evictedBatches).isEmpty();
    }

    @Test
    void foldsOldMessagesIntoLeadingSystemSummary() {
        var m = memory(4, 2);
        for (int i = 0; i < 5; i++) {
            m.add("c", new UserMessage("u" + i));
        }
        List<Message> out = m.get("c");
        assertThat(out.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(out.get(0).getText()).contains("[3]");
        assertThat(out).hasSize(1 + 2);
        assertThat(out.get(2).getText()).isEqualTo("u4");
    }

    @Test
    void conversationsAreIsolatedAndClearable() {
        var m = memory(4, 2);
        m.add("a", new UserMessage("x"));
        assertThat(m.get("b")).isEmpty();
        m.clear("a");
        assertThat(m.get("a")).isEmpty();
    }

    @Test
    void neverStoresSystemMessages() {
        var m = memory(4, 2);
        m.add("c", List.of(new SystemMessage("sys"), new UserMessage("hi")));
        assertThat(m.get("c")).extracting(Message::getText).containsExactly("hi");
    }

    @Test
    void keepsHistoryWhenSummarizerThrows() {
        var m = new SummarizingChatMemory(4, 2, (summary, evicted) -> {
            throw new IllegalStateException("summarizer unavailable");
        });
        m.add("c", List.of(
                new UserMessage("a"),
                new UserMessage("b"),
                new UserMessage("c"),
                new UserMessage("d")));

        assertThatThrownBy(() -> m.add("c", List.of(new UserMessage("e"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("summarizer unavailable");
        assertThat(m.get("c")).extracting(Message::getText)
                .containsExactly("a", "b", "c", "d", "e");
        assertThat(m.summary("c")).isEmpty();
    }

    @Test
    void rejectsInvalidThresholds() {
        assertThatThrownBy(() -> memory(2, 2)).isInstanceOf(IllegalArgumentException.class);
    }
}
