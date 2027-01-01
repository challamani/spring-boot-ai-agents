package io.github.challamani.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import io.github.challamani.agents.memory.ContextAgentRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
    static void props(DynamicPropertyRegistry r) throws Exception {
        r.add("app.memory.store-dir", () -> {
            try {
                return Files.createTempDirectory("lc4j-test").toString();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        r.add("app.memory.summary-trigger", () -> 4);
        r.add("app.memory.summary-keep-recent", () -> 2);
    }

    @Autowired MockMvc mvc;
    @Autowired ScriptedChatModel llm;
    @Autowired ContextAgentRegistry contextAgents;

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
        llm.script(r -> AiMessage.from("pong"));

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
        llm.script(r -> ScriptedChatModel.hasToolResult(r)
                ? AiMessage.from("Your order: " + ScriptedChatModel.lastToolResult(r))
                : ScriptedChatModel.toolCall("orderStatus", "{\"orderId\":\"ord-1001\"}"));

        mvc.perform(post("/api/tools/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Where is ORD-1001?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("status=SHIPPED")));

        assertThat(llm.requests).hasSize(2); // 1) model asks for the tool, 2) model sees the result
    }

    @Test
    void windowMemoryReplaysHistoryPerSession() throws Exception {
        llm.script(r -> AiMessage.from("ok"));

        call("/api/memory/chat", "{\"sessionId\":\"ana\",\"message\":\"My name is Ana\"}");
        call("/api/memory/chat", "{\"sessionId\":\"bob\",\"message\":\"I like Go\"}");
        call("/api/memory/chat", "{\"sessionId\":\"ana\",\"message\":\"What is my name?\"}");

        ChatRequest last = llm.requests.get(2);
        assertThat(last.messages()).contains(UserMessage.from("My name is Ana"));
        assertThat(last.messages()).doesNotContain(UserMessage.from("I like Go"));
    }

    @Test
    void summarisingMemoryCompressesOldTurnsAndStillCarriesThem() throws Exception {
        llm.script(r -> ScriptedChatModel.system(r).contains("rolling summary")
                ? AiMessage.from("SUMMARY: user is Ana")
                : AiMessage.from("ok"));

        for (int i = 0; i < 5; i++) {
            call("/api/context/chat", "{\"sessionId\":\"c1\",\"message\":\"turn " + i + "\"}");
        }

        ChatRequest last = llm.requests.stream()
                .filter(r -> ScriptedChatModel.system(r).contains("personal assistant"))
                .reduce((a, b) -> b)
                .orElseThrow();
        assertThat(ScriptedChatModel.system(last)).contains("SUMMARY: user is Ana");
        assertThat(last.messages().size()).isLessThanOrEqualTo(4); // system + at most keepRecent + new question
    }

    @Test
    void longTermFactsAreStoredThroughToolsAndAreIsolatedPerSession() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        llm.script(r -> calls.getAndIncrement() == 0
                ? ScriptedChatModel.toolCall("rememberFact", "{\"key\":\"city\",\"value\":\"Lisbon\"}")
                : AiMessage.from("Noted"));

        call("/api/context/chat", "{\"sessionId\":\"f1\",\"message\":\"I live in Lisbon\"}");

        assertThat(contextAgents.session("f1").facts().snapshot()).containsEntry("city", "Lisbon");
        assertThat(contextAgents.session("f2").facts().snapshot()).isEmpty();
    }

    @Test
    void articlePipelineRevisesUntilReviewerApproves() throws Exception {
        AtomicInteger reviews = new AtomicInteger();
        llm.script(r -> {
            String sys = ScriptedChatModel.system(r);
            if (sys.contains("planner")) {
                return AiMessage.from("- intro\n- body");
            } else if (sys.contains("researcher")) {
                return ScriptedChatModel.hasToolResult(r)
                        ? AiMessage.from("NOTES: " + ScriptedChatModel.lastToolResult(r))
                        : ScriptedChatModel.toolCall("searchKnowledgeBase", "{\"query\":\"memory\"}");
            } else if (sys.contains("technical writer")) {
                return AiMessage.from("DRAFT v" + (reviews.get() + 1));
            } else if (sys.contains("strict reviewer")) {
                if (!ScriptedChatModel.lastUser(r).contains("Outline:\n- intro\n- body")) {
                    return AiMessage.from("{\"approved\":false,\"feedback\":\"outline missing\"}");
                }
                return reviews.incrementAndGet() == 1
                        ? AiMessage.from("{\"approved\":false,\"feedback\":\"too vague\"}")
                        : AiMessage.from("{\"approved\":true,\"feedback\":\"\"}");
            }
            return AiMessage.from("?");
        });

        mvc.perform(post("/api/orchestrator/article").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"agent memory\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(true))
                .andExpect(jsonPath("$.revisions").value(1))
                .andExpect(jsonPath("$.draft").value("DRAFT v2"))
                .andExpect(jsonPath("$.notes").value(org.hamcrest.Matchers.containsString("Chat memory")))
                .andExpect(jsonPath("$.trace.length()").value(6)); // plan, research, write, review, write, review
    }

    @Test
    void articlePipelineStopsAfterMaxRevisionsWhenReviewerNeverApproves() throws Exception {
        llm.script(r -> {
            String sys = ScriptedChatModel.system(r);
            if (sys.contains("strict reviewer")) {
                return AiMessage.from("not json at all");
            }
            if (sys.contains("researcher") && !ScriptedChatModel.hasToolResult(r)) {
                return ScriptedChatModel.toolCall("searchKnowledgeBase", "{\"query\":\"x\"}");
            }
            return AiMessage.from("text");
        });

        mvc.perform(post("/api/orchestrator/article").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"anything\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approved").value(false))
                .andExpect(jsonPath("$.revisions").value(2));
    }

    @Test
    void routerSendsOrderQuestionsToTheSupportAgent() throws Exception {
        llm.script(r -> {
            if (ScriptedChatModel.system(r).contains("Classify")) {
                return AiMessage.from("ORDER_SUPPORT");
            }
            return ScriptedChatModel.hasToolResult(r)
                    ? AiMessage.from("It is " + ScriptedChatModel.lastToolResult(r))
                    : ScriptedChatModel.toolCall("orderStatus", "{\"orderId\":\"ORD-1002\"}");
        });

        mvc.perform(post("/api/orchestrator/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"status of ORD-1002?\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("ORDER_SUPPORT"))
                .andExpect(jsonPath("$.reply").value(org.hamcrest.Matchers.containsString("PROCESSING")));
    }

    @Test
    void routerFallsBackToSmallTalkWhenClassificationIsGarbage() throws Exception {
        llm.script(r -> ScriptedChatModel.system(r).contains("Classify") ? AiMessage.from("banana") : AiMessage.from("hi!"));

        mvc.perform(post("/api/orchestrator/chat").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"hello\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.intent").value("SMALL_TALK"))
                .andExpect(jsonPath("$.reply").value("hi!"));
    }
}
