package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
            assertThat(files.map(p -> p.getFileName().toString()))
                    .containsExactly("__u16_002e002e002f002e002e002f006500760069006c.json");
        }
        assertThat(new FileChatMemoryRepository(dir).findConversationIds()).containsExactly("../../evil");
    }

    @Test
    void preservesUnpairedSurrogatesForFindConversationIds() {
        var repo = new FileChatMemoryRepository(dir);
        String id = "x" + (char) 0xd800 + "y";
        repo.saveAll(id, List.of(new UserMessage("surrogate")));

        assertThat(repo.findConversationIds()).containsExactly(id);
        assertThat(repo.findByConversationId(id)).extracting(Message::getText).containsExactly("surrogate");
    }

    @Test
    void doesNotExposeAmbiguousLegacyNamesFromListing() throws Exception {
        var repo = new FileChatMemoryRepository(dir);
        Files.writeString(dir.resolve("Alice.json"), "[]");
        Files.writeString(dir.resolve("a_b.json"), "[]");
        Files.writeString(dir.resolve("a-b.json"), "[]");
        Files.writeString(dir.resolve("______evil.json"), "[]");

        assertThat(repo.findConversationIds()).isEmpty();
    }

    @Test
    void listsOnlyCanonicalEncodedFilenames() throws Exception {
        var repo = new FileChatMemoryRepository(dir);
        repo.saveAll("Alice", List.of(new UserMessage("hello")));
        Files.writeString(dir.resolve("__u16_0061006c0069006365.json"), "[]");
        Files.writeString(dir.resolve("__u16_002F.json"), "[]");
        Files.writeString(dir.resolve("__u16_0020.json"), "[]");
        Files.writeString(dir.resolve("__u16_zzzz.json"), "[]");

        assertThat(repo.findConversationIds()).containsExactly("Alice");
        assertThat(repo.findByConversationId("Alice")).extracting(Message::getText).containsExactly("hello");
    }

    @Test
    void keepsDistinctIdsInDistinctFiles() {
        var repo = new FileChatMemoryRepository(dir);
        repo.saveAll("a/b", List.of(new UserMessage("slash")));
        repo.saveAll("a_b", List.of(new UserMessage("underscore")));
        repo.saveAll("Alice", List.of(new UserMessage("upper")));
        repo.saveAll("alice", List.of(new UserMessage("lower")));

        assertThat(repo.findByConversationId("a/b")).extracting(Message::getText).containsExactly("slash");
        assertThat(repo.findByConversationId("a_b")).extracting(Message::getText).containsExactly("underscore");
        assertThat(repo.findByConversationId("Alice")).extracting(Message::getText).containsExactly("upper");
        assertThat(repo.findByConversationId("alice")).extracting(Message::getText).containsExactly("lower");
    }

    @Test
    void rejectsNullAndBlankIds() {
        var repo = new FileChatMemoryRepository(dir);
        assertThatThrownBy(() -> repo.findByConversationId(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repo.saveAll("  ", List.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void ignoresDirectoriesAndSymbolicLinksWhenListingIds() throws Exception {
        Files.createDirectory(dir.resolve("folder.json"));
        var outside = Files.createTempFile(dir.getParent(), "outside-", ".json");
        Files.writeString(outside, "[]");
        Files.createSymbolicLink(dir.resolve("linked.json"), outside);

        assertThat(new FileChatMemoryRepository(dir).findConversationIds()).isEmpty();
    }

    @Test
    void rejectsSymbolicLinkFiles() throws Exception {
        var repo = new FileChatMemoryRepository(dir);
        var outside = Files.createTempFile(dir.getParent(), "outside-", ".json");
        Files.writeString(outside, "[]");
        Files.createSymbolicLink(dir.resolve("alice.json"), outside);

        assertThatThrownBy(() -> repo.findByConversationId("alice")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> repo.saveAll("alice", List.of(new UserMessage("x"))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
