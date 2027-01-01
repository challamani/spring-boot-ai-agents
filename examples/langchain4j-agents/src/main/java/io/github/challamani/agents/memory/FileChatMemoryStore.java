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
import java.util.HexFormat;
import java.util.List;

/**
 * Step 4b: memory that survives a restart. LangChain4j ships the JSON (de)serialisers,
 * we only decide WHERE to put the bytes. Swap the file for Redis/JDBC/Mongo in production.
 */
public class FileChatMemoryStore implements ChatMemoryStore {

    private final Path dir;

    public FileChatMemoryStore(Path dir) {
        try {
            Files.createDirectories(dir);
            this.dir = dir.toAbsolutePath().normalize().toRealPath();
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
        if (memoryId == null) {
            throw new IllegalArgumentException("memoryId must not be null");
        }
        String id = String.valueOf(memoryId);
        if (id.isBlank()) {
            throw new IllegalArgumentException("memoryId must not be blank");
        }

        String filename;
        if (id.matches("[a-z0-9]+")) {
            filename = id;
        } else {
            filename = "__u16_" + HexFormat.of().formatHex(encodeUtf16CodeUnits(id));
        }
        Path file = dir.resolve(filename + ".json").normalize();
        if (!file.getParent().equals(dir)) {
            throw new IllegalArgumentException("memoryId maps outside the store directory");
        }
        if (Files.isSymbolicLink(file)) {
            throw new IllegalArgumentException("memoryId maps to a symbolic link");
        }
        return file;
    }

    private static byte[] encodeUtf16CodeUnits(String id) {
        byte[] bytes = new byte[id.length() * 2];
        for (int i = 0; i < id.length(); i++) {
            char ch = id.charAt(i);
            bytes[i * 2] = (byte) (ch >>> 8);
            bytes[i * 2 + 1] = (byte) ch;
        }
        return bytes;
    }
}
