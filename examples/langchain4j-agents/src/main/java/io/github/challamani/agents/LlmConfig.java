package io.github.challamani.agents;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.ollama.OllamaChatModel;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Step 1: the only place that knows we talk to Ollama. Everything else depends on {@link ChatModel}. */
@Configuration
public class LlmConfig {

    @Bean
    ChatModel chatModel(
            @Value("${app.ollama.base-url}") String baseUrl,
            @Value("${app.ollama.model}") String model,
            @Value("${app.ollama.temperature}") double temperature,
            @Value("${app.ollama.timeout-seconds}") long timeoutSeconds,
            @Value("${app.ollama.num-ctx}") int numCtx) {
        return OllamaChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(model)
                .temperature(temperature)
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .numCtx(numCtx) // Ollama silently truncates prompts beyond its context size (chapter 8)
                .build();
    }
}
