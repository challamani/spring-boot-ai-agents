package io.github.challamani.agents.memory;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Step 4b: memory that survives a restart. LangChain4j ships the JSON (de)serialisers,
 * we only decide WHERE to put the bytes. Swap the file for Redis/JDBC/Mongo in production.
 */
public class FileChatMemoryStore implements ChatMemoryStore {

    private final Path dir;

    public FileChatMemoryStore(Path dir) {
        this.dir = dir;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        Path file = fileFor(memoryId);
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            return ChatMessageDeserializer.messagesFromJson(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        try {
            Files.writeString(fileFor(memoryId), ChatMessageSerializer.messagesToJson(messages), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void deleteMessages(Object memoryId) {
        try {
            Files.deleteIfExists(fileFor(memoryId));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Path fileFor(Object memoryId) {
        // Never use user input as a file name directly (path traversal).
        String safe = String.valueOf(memoryId).replaceAll("[^A-Za-z0-9_-]", "_");
        return dir.resolve(safe + ".json");
    }
}
