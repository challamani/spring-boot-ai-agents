package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import io.github.challamani.agents.memory.SummarizingChatMemory;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SummarizingChatMemoryTest {

    private final List<List<ChatMessage>> evictedBatches = new ArrayList<>();

    private SummarizingChatMemory memory(int trigger, int keep) {
        return new SummarizingChatMemory("s1", trigger, keep, (summary, evicted) -> {
            evictedBatches.add(evicted);
            return summary + "[" + evicted.size() + "]";
        });
    }

    @Test
    void keepsEverythingBelowTrigger() {
        var m = memory(4, 2);
        m.add(UserMessage.from("a"));
        m.add(AiMessage.from("b"));
        assertThat(m.messages()).hasSize(2);
        assertThat(evictedBatches).isEmpty();
    }

    @Test
    void foldsOldMessagesIntoSummaryInsideTheSystemMessage() {
        var m = memory(4, 2);
        m.add(SystemMessage.from("You are helpful."));
        for (int i = 0; i < 5; i++) {
            m.add(UserMessage.from("u" + i));
        }
        List<ChatMessage> out = m.messages();
        assertThat(out.get(0)).isInstanceOf(SystemMessage.class);
        assertThat(((SystemMessage) out.get(0)).text()).startsWith("You are helpful.").contains("[3]");
        assertThat(out).hasSize(1 + 2); // system + keepRecent
        assertThat(evictedBatches.get(0)).hasSize(3);
    }

    @Test
    void neverStartsRecentHistoryWithAnOrphanToolResult() {
        var m = memory(3, 2);
        m.add(UserMessage.from("q"));
        m.add(AiMessage.from("calling"));
        m.add(ToolExecutionResultMessage.from("1", "orderStatus", "SHIPPED"));
        m.add(AiMessage.from("done")); // 4 > 3 -> cut at index 2, which is a tool result
        assertThat(m.messages())
                .filteredOn(x -> !(x instanceof SystemMessage))
                .containsExactly(AiMessage.from("done"));
    }

    @Test
    void rejectsInvalidThresholds() {
        assertThatThrownBy(() -> memory(2, 2)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rendersConversationAsText() {
        String text = SummarizingChatMemory.render(
                List.of(UserMessage.from("hi"), AiMessage.from("hello"), ToolExecutionResultMessage.from("1", "t", "r")));
        assertThat(text).contains("User: hi").contains("Assistant: hello").contains("Tool t returned: r");
    }
}
