package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
            assertThat(files.map(p -> p.getFileName().toString()))
                    .containsExactly("__u16_002e002e002f002e002e002f006500760069006c.json");
        }
        assertThat(store.getMessages("../../evil")).containsExactly(UserMessage.from("x"));
    }

    @Test
    void preservesUnpairedSurrogatesInIds() {
        var store = new FileChatMemoryStore(dir);
        String id = "x" + (char) 0xd800 + "y";
        store.updateMessages(id, List.of(UserMessage.from("surrogate")));

        assertThat(store.getMessages(id)).containsExactly(UserMessage.from("surrogate"));
        assertThat(dir.resolve("__u16_0078d8000079.json").toFile()).exists();
    }

    @Test
    void keepsDistinctIdsInDistinctFiles() {
        var store = new FileChatMemoryStore(dir);
        store.updateMessages("a/b", List.of(UserMessage.from("slash")));
        store.updateMessages("a_b", List.of(UserMessage.from("underscore")));
        store.updateMessages("Alice", List.of(UserMessage.from("upper")));
        store.updateMessages("alice", List.of(UserMessage.from("lower")));

        assertThat(store.getMessages("a/b")).containsExactly(UserMessage.from("slash"));
        assertThat(store.getMessages("a_b")).containsExactly(UserMessage.from("underscore"));
        assertThat(store.getMessages("Alice")).containsExactly(UserMessage.from("upper"));
        assertThat(store.getMessages("alice")).containsExactly(UserMessage.from("lower"));
    }

    @Test
    void rejectsNullAndBlankIds() {
        var store = new FileChatMemoryStore(dir);
        assertThatThrownBy(() -> store.getMessages(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store.updateMessages("  ", List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsSymbolicLinkFiles() throws Exception {
        var store = new FileChatMemoryStore(dir);
        Path outside = Files.createTempFile(dir.getParent(), "outside-", ".json");
        Files.writeString(outside, "[]");
        Files.createSymbolicLink(dir.resolve("alice.json"), outside);

        assertThatThrownBy(() -> store.getMessages("alice"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> store.updateMessages("alice", List.of(UserMessage.from("x"))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
