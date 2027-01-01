package io.github.challamani.agents.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.LinkOption;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * Step 4b: memory that survives a restart. Spring AI gives you the {@link ChatMemoryRepository} seam
 * (there are JDBC/Cassandra/Neo4j implementations too); this one stores one JSON file per conversation.
 */
public class FileChatMemoryRepository implements ChatMemoryRepository {

    private record Stored(String role, String text) {}

    private static final TypeReference<List<Stored>> TYPE = new TypeReference<>() {};

    private final Path dir;
    private final ObjectMapper mapper = new ObjectMapper();

    public FileChatMemoryRepository(Path dir) {
        try {
            Files.createDirectories(dir);
            this.dir = dir.toAbsolutePath().normalize().toRealPath();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<String> findConversationIds() {
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS))
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - ".json".length()))
                    .map(FileChatMemoryRepository::conversationIdFromFilename)
                    .filter(Objects::nonNull)
                    .sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        Path file = fileFor(conversationId);
        if (!Files.exists(file)) {
            return List.of();
        }
        try {
            return mapper.readValue(file.toFile(), TYPE).stream().map(FileChatMemoryRepository::toMessage).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void saveAll(String conversationId, List<Message> messages) {
        List<Stored> stored = messages.stream()
                .map(m -> new Stored(m.getMessageType().name(), m.getText()))
                .toList();
        try {
            mapper.writeValue(fileFor(conversationId).toFile(), stored);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void deleteByConversationId(String conversationId) {
        try {
            Files.deleteIfExists(fileFor(conversationId));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Message toMessage(Stored s) {
        return switch (s.role()) {
            case "USER" -> new UserMessage(s.text());
            case "SYSTEM" -> new SystemMessage(s.text());
            default -> new AssistantMessage(s.text());
        };
    }

    private Path fileFor(String conversationId) {
        if (conversationId == null) {
            throw new IllegalArgumentException("conversationId must not be null");
        }
        if (conversationId.isBlank()) {
            throw new IllegalArgumentException("conversationId must not be blank");
        }

        Path file = dir.resolve(filenameFor(conversationId) + ".json").normalize();
        if (!file.getParent().equals(dir)) {
            throw new IllegalArgumentException("conversationId maps outside the store directory");
        }
        if (Files.isSymbolicLink(file)) {
            throw new IllegalArgumentException("conversationId maps to a symbolic link");
        }
        return file;
    }

    private static String filenameFor(String conversationId) {
        if (conversationId.matches("[a-z0-9]+")) {
            return conversationId;
        }
        return "__u16_" + HexFormat.of().formatHex(encodeUtf16CodeUnits(conversationId));
    }

    private static String conversationIdFromFilename(String filename) {
        if (!filename.startsWith("__u16_")) {
            return filename.matches("[a-z0-9]+") ? filename : null;
        }
        String hex = filename.substring("__u16_".length());
        if (hex.isEmpty() || (hex.length() & 1) != 0 || (hex.length() & 3) != 0) {
            return null;
        }
        try {
            byte[] bytes = HexFormat.of().parseHex(hex);
            char[] chars = new char[bytes.length / 2];
            for (int i = 0; i < chars.length; i++) {
                chars[i] = (char) (((bytes[i * 2] & 0xff) << 8) | (bytes[i * 2 + 1] & 0xff));
            }
            String id = new String(chars);
            return !id.isBlank() && filenameFor(id).equals(filename) ? id : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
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
