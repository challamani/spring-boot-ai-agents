package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assumptions.assumeThat;

import dev.langchain4j.model.chat.ChatModel;
import io.github.challamani.agents.basics.BasicAgent;
import io.github.challamani.agents.memory.ContextAgentRegistry;
import io.github.challamani.agents.tools.SupportAgent;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Talks to a REAL local Ollama. Run with:  mvn test -Plive
 * Skipped (not failed) when Ollama is not reachable, unless OLLAMA_REQUIRED=true. Assertions are deliberately loose: LLMs are not deterministic.
 */
@SpringBootTest
class OllamaLiveTest {

    @BeforeAll
    static void ollamaMustBeUp() {
        String base = System.getenv().getOrDefault("OLLAMA_BASE_URL", "http://localhost:11434");
        boolean up;
        try {
            var res = HttpClient.newHttpClient().send(
                    HttpRequest.newBuilder(URI.create(base + "/api/tags")).build(), HttpResponse.BodyHandlers.discarding());
            up = res.statusCode() == 200;
        } catch (Exception e) {
            up = false;
        }
        if (Boolean.parseBoolean(System.getenv("OLLAMA_REQUIRED"))) {
            // CI sets this so a missing Ollama fails the build instead of silently skipping every test
            assertThat(up).as("Ollama reachable at " + base).isTrue();
        } else {
            assumeThat(up).as("Ollama reachable at " + base).isTrue();
        }
    }

    @Autowired BasicAgent basic;
    @Autowired SupportAgent support;
    @Autowired ContextAgentRegistry contextAgents;
    @Autowired ChatModel model;

    @Test
    void basicAgentAnswers() {
        assertThat(basic.chat("What is the capital of France?")).containsIgnoringCase("paris");
    }

    @Test
    void supportAgentUsesToolData() {
        assertThat(support.chat("What is the status of order ORD-1001?")).containsIgnoringCase("shipped");
    }

    @Test
    void contextAgentRemembersAcrossTurns() {
        var agent = contextAgents.session("live-1").agent();
        agent.chat("Hi, my name is Priya and I live in Pune. Please remember that.");
        assertThat(agent.chat("What is my name?")).containsIgnoringCase("priya");
    }
}
