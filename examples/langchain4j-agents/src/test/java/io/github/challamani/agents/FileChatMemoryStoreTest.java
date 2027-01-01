package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import io.github.challamani.agents.memory.FileChatMemoryStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FileChatMemoryStoreTest {

    @TempDir
    Path dir;

    @Test
    void roundTripsMessagesAcrossInstances() {
        new FileChatMemoryStore(dir).updateMessages("alice", List.of(UserMessage.from("hi"), AiMessage.from("hello")));

        var reloaded = new FileChatMemoryStore(dir).getMessages("alice");

        assertThat(reloaded).containsExactly(UserMessage.from("hi"), AiMessage.from("hello"));
    }

    @Test
    void unknownIdIsEmptyAndDeleteIsIdempotent() {
        var store = new FileChatMemoryStore(dir);
        assertThat(store.getMessages("nobody")).isEmpty();
        store.deleteMessages("nobody");
    }

    @Test
    void sanitisesMemoryIdsSoTheyCannotEscapeTheDirectory() throws Exception {
        var store = new FileChatMemoryStore(dir);
        store.updateMessages("../../evil", List.of(UserMessage.from("x")));
        try (var files = Files.list(dir)) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly("______evil.json");
        }
    }
}
