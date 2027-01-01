package io.github.challamani.agents;

import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * A fake LLM for tests: a function from the request to the reply. Lets us verify prompts, tool round-trips and
 * memory deterministically, without Ollama.
 */
public class ScriptedChatModel implements ChatModel {

    public final List<ChatRequest> requests = new CopyOnWriteArrayList<>();
    private volatile Function<ChatRequest, AiMessage> script = r -> AiMessage.from("default");

    public void script(Function<ChatRequest, AiMessage> script) {
        this.script = script;
    }

    public void reset() {
        requests.clear();
        script = r -> AiMessage.from("default");
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        requests.add(request);
        return ChatResponse.builder().aiMessage(script.apply(request)).build();
    }

    // ---- helpers for writing scripts ----

    public static String system(ChatRequest r) {
        return r.messages().stream()
                .filter(SystemMessage.class::isInstance)
                .map(m -> ((SystemMessage) m).text())
                .findFirst()
                .orElse("");
    }

    public static String lastUser(ChatRequest r) {
        List<ChatMessage> ms = r.messages();
        for (int i = ms.size() - 1; i >= 0; i--) {
            if (ms.get(i) instanceof UserMessage u) {
                return u.singleText();
            }
        }
        return "";
    }

    public static boolean hasToolResult(ChatRequest r) {
        return r.messages().stream().anyMatch(ToolExecutionResultMessage.class::isInstance);
    }

    public static String lastToolResult(ChatRequest r) {
        return r.messages().stream()
                .filter(ToolExecutionResultMessage.class::isInstance)
                .map(m -> ((ToolExecutionResultMessage) m).text())
                .reduce((a, b) -> b)
                .orElse("");
    }

    public static AiMessage toolCall(String name, String jsonArgs) {
        return AiMessage.from(ToolExecutionRequest.builder()
                .id("call-" + name)
                .name(name)
                .arguments(jsonArgs)
                .build());
    }
}
