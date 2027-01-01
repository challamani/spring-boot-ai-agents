package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.challamani.agents.memory.ContextAgent;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/** Exercises every endpoint end to end (controller -> agent -> memory/tools) against a scripted fake LLM. */
@SpringBootTest
@AutoConfigureMockMvc
class AgentsApiTest {

    @TestConfiguration
    static class FakeLlm {
        @Bean
        @Primary
        ScriptedChatModel scriptedChatModel() {
            return new ScriptedChatModel();
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("app.memory.store-dir", () -> {
            try {
                return Files.createTempDirectory("springai-test").toString();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        r.add("app.memory.summary-trigger", () -> 4);
        r.add("app.memory.summary-keep-recent", () -> 2);
    }

    @Autowired MockMvc mvc;
    @Autowired ScriptedChatModel llm;
    @Autowired ContextAgent contextAgent;

    @BeforeEach
    void resetLlm() {
        llm.reset();
    }

    private String call(String url, String json) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    void basicAgentSendsSystemPromptAndReturnsModelReply() throws Exception {
        llm.script(p -> ScriptedChatModel.say("pong"));

        mvc.perform(post("/api/basic/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"ping\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("pong"));

        assertThat(ScriptedChatModel.system(llm.requests.get(0))).contains("concise");
        assertThat(ScriptedChatModel.lastUser(llm.requests.get(0))).isEqualTo("ping");
    }

    @Test
    void blankMessageIsRejected() throws Exception {
        mvc.perform(post("/api/basic/chat").contentType(MediaType.APPLICATION_JSON).content("{\"message\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void toolAgentCallsJavaMethodAndFeedsResultBackToTheModel() throws Exception {
        llm.script(p -> ScriptedChatModel.hasToolResult(p)
                ? ScriptedChatModel.say("Your order: " + ScriptedChatModel.lastToolResult(p))
                : ScriptedChatModel.toolCall("orderStatus", "{\"orderId\":\"ord-1001\"}"));

        mvc.perform(post("/api/tools/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Where is ORD-1001?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(containsString("status=SHIPPED")));

        assertThat(llm.requests).hasSize(2); // 1) model asks for the tool, 2) model sees the result
    }

    @Test
    void windowMemoryReplaysHistoryPerSession() throws Exception {
        llm.script(p -> ScriptedChatModel.say("ok"));

        call("/api/memory/chat", "{\"sessionId\":\"ana\",\"message\":\"My name is Ana\"}");
        call("/api/memory/chat", "{\"sessionId\":\"bob\",\"message\":\"I like Go\"}");
        call("/api/memory/chat", "{\"sessionId\":\"ana\",\"message\":\"What is my name?\"}");

        Prompt last = llm.requests.get(2);
        assertThat(last.getInstructions()).filteredOn(UserMessage.class::isInstance)
                .extracting(m -> m.getText())
                .contains("My name is Ana", "What is my name?")
                .doesNotContain("I like Go");
    }

    @Test
    void contextMemoryReplaysHistoryPerSession() {
        llm.script(p -> ScriptedChatModel.say("ok"));

        contextAgent.chat("context-ana", "My name is Ana");
        contextAgent.chat("context-bob", "I like Go");
        contextAgent.chat("context-ana", "What is my name?");

        Prompt last = llm.requests.get(2);
        assertThat(last.getInstructions()).filteredOn(UserMessage.class::isInstance)
                .extracting(m -> m.getText())
                .contains("My name is Ana", "What is my name?")
                .doesNotContain("I like Go");
    }

    @Test
    void summarisingMemoryCompressesOldTurnsAndStillCarriesThem() throws Exception {
        llm.script(p -> ScriptedChatModel.system(p).contains("rolling summary")
                ? ScriptedChatModel.say("SUMMARY: user is Ana")
                : ScriptedChatModel.say("ok"));

        for (int i = 0; i < 5; i++) {
            call("/api/context/chat", "{\"sessionId\":\"c1\",\"message\":\"turn " + i + "\"}");
        }

        Prompt last = llm.requests.stream()
                .filter(p -> ScriptedChatModel.system(p).contains("personal assistant"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertThat(ScriptedChatModel.system(last)).contains("SUMMARY: user is Ana");
        assertThat(last.getInstructions().size()).isLessThanOrEqualTo(5); // system + summary + keepRecent + new question
        assertThat(contextAgent.memory().summary("c1")).isEqualTo("SUMMARY: user is Ana");
    }

    @Test
    void longTermFactsAreStoredThroughToolsAndAreIsolatedPerSession() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        llm.script(p -> calls.getAndIncrement() == 0
                ? ScriptedChatModel.toolCall("rememberFact", "{\"key\":\"city\",\"value\":\"Lisbon\"}")
                : ScriptedChatModel.say("Noted"));

        call("/api/context/chat", "{\"sessionId\":\"f1\",\"message\":\"I live in Lisbon\"}");

        assertThat(contextAgent.facts("f1").snapshot()).containsEntry("city", "Lisbon");
        assertThat(contextAgent.facts("f2").snapshot()).isEmpty();
    }

    @Test
    void articlePipelineRevisesUntilReviewerApproves() throws Exception {
        AtomicInteger reviews = new AtomicInteger();
        llm.script(p -> {
            String sys = ScriptedChatModel.system(p);
            if (sys.contains("planner")) {
                return ScriptedChatModel.say("- intro\n- body");
            } else if (sys.contains("researcher")) {
                return ScriptedChatModel.hasToolResult(p)
                        ? ScriptedChatModel.say("NOTES: " + ScriptedChatModel.lastToolResult(p))
                        : ScriptedChatModel.toolCall("searchKnowledgeBase", "{\"query\":\"memory\"}");
            } else if (sys.contains("technical writer")) {
                return ScriptedChatModel.say("DRAFT v" + (reviews.get() + 1));
            } else if (sys.contains("strict reviewer")) {
                if (!ScriptedChatModel.lastUser(p).contains("Outline:\n- intro\n- body")) {
                    return ScriptedChatModel.say("{\"approved\":false,\"feedback\":\"outline missing\"}");
                }
                return reviews.incrementAndGet() == 1
                        ? ScriptedChatModel.say("{\"approved\":false,\"feedback\":\"too vague\"}")
                        : ScriptedChatModel.say("{\"approved\":true,\"feedback\":\"\"}");
            }
            return ScriptedChatModel.say("?");
        });

        mvc.perform(post("/api/orchestrator/article").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"agent memory\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(true))
                .andExpect(jsonPath("$.revisions").value(1))
                .andExpect(jsonPath("$.draft").value("DRAFT v2"))
                .andExpect(jsonPath("$.notes").value(containsString("Chat memory")))
                .andExpect(jsonPath("$.trace.length()").value(6)); // plan, research, write, review, write, review
    }

    @Test
    void articlePipelineStopsAfterMaxRevisionsWhenReviewerNeverApproves() throws Exception {
        llm.script(p -> {
            String sys = ScriptedChatModel.system(p);
            if (sys.contains("strict reviewer")) {
                return ScriptedChatModel.say("not json at all");
            }
            if (sys.contains("researcher") && !ScriptedChatModel.hasToolResult(p)) {
                return ScriptedChatModel.toolCall("searchKnowledgeBase", "{\"query\":\"x\"}");
            }
            return ScriptedChatModel.say("text");
        });

        mvc.perform(post("/api/orchestrator/article").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"anything\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(false))
                .andExpect(jsonPath("$.revisions").value(2));
    }

    @Test
    void routerSendsOrderQuestionsToTheSupportAgent() throws Exception {
        llm.script(p -> {
            if (ScriptedChatModel.system(p).contains("Classify")) {
                return ScriptedChatModel.say("ORDER_SUPPORT");
            }
            return ScriptedChatModel.hasToolResult(p)
                    ? ScriptedChatModel.say("It is " + ScriptedChatModel.lastToolResult(p))
                    : ScriptedChatModel.toolCall("orderStatus", "{\"orderId\":\"ORD-1002\"}");
        });

        mvc.perform(post("/api/orchestrator/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"status of ORD-1002?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("ORDER_SUPPORT"))
                .andExpect(jsonPath("$.reply").value(containsString("PROCESSING")));
    }

    @Test
    void routerFallsBackToSmallTalkWhenClassificationIsGarbage() throws Exception {
        llm.script(p -> ScriptedChatModel.system(p).contains("Classify")
                ? ScriptedChatModel.say("banana")
                : ScriptedChatModel.say("hi!"));

        mvc.perform(post("/api/orchestrator/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("SMALL_TALK"))
                .andExpect(jsonPath("$.reply").value("hi!"));
    }
}
