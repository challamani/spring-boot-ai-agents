package io.github.challamani.agents.memory;

import java.nio.file.Path;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MemoryConfig {

    /** Replaces Spring AI's default in-memory repository (it backs off when it finds a bean of this type). */
    @Bean
    ChatMemoryRepository chatMemoryRepository(@Value("${app.memory.store-dir}") String dir) {
        return new FileChatMemoryRepository(Path.of(dir));
    }
}
