package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.challamani.agents.memory.FileChatMemoryRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

class FileChatMemoryRepositoryTest {

    @TempDir
    Path dir;

    @Test
    void roundTripsMessagesAcrossInstances() {
        new FileChatMemoryRepository(dir).saveAll("alice", List.of(new UserMessage("hi"), new AssistantMessage("hello")));

        var repo = new FileChatMemoryRepository(dir);

        List<Message> loaded = repo.findByConversationId("alice");
        assertThat(loaded).extracting(Message::getText).containsExactly("hi", "hello");
        assertThat(loaded.get(0)).isInstanceOf(UserMessage.class);
        assertThat(loaded.get(1)).isInstanceOf(AssistantMessage.class);
        assertThat(repo.findConversationIds()).containsExactly("alice");
    }

    @Test
    void unknownIdIsEmptyAndDeleteIsIdempotent() {
        var repo = new FileChatMemoryRepository(dir);
        assertThat(repo.findByConversationId("nobody")).isEmpty();
        repo.deleteByConversationId("nobody");
    }

    @Test
    void sanitisesConversationIdsSoTheyCannotEscapeTheDirectory() throws Exception {
        new FileChatMemoryRepository(dir).saveAll("../../evil", List.of(new UserMessage("x")));
        try (var files = Files.list(dir)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly("______evil.json");
        }
    }
}
