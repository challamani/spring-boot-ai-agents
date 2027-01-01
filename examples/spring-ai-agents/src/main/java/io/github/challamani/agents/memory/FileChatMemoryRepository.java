package io.github.challamani.agents.memory;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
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
        this.dir = dir;
        try {
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public List<String> findConversationIds() {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - ".json".length()))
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
        // Never use user input as a file name directly (path traversal).
        return dir.resolve(conversationId.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
    }
}
