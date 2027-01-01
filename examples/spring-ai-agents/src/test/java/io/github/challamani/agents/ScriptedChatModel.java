package io.github.challamani.agents;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;

/**
 * A fake LLM for tests: a function from the prompt to the reply. Like the real chat models it runs the
 * tool-calling loop itself (via ToolCallingManager), so @Tool methods really execute.
 */
public class ScriptedChatModel implements ChatModel {

    public final List<Prompt> requests = new CopyOnWriteArrayList<>();
    private final ToolCallingManager toolCallingManager = ToolCallingManager.builder().build();
    private volatile Function<Prompt, AssistantMessage> script = p -> new AssistantMessage("default");

    public void script(Function<Prompt, AssistantMessage> script) {
        this.script = script;
    }

    public void reset() {
        requests.clear();
        script = p -> new AssistantMessage("default");
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        requests.add(prompt);
        ChatResponse response = new ChatResponse(List.of(new Generation(script.apply(prompt))));
        if (response.hasToolCalls()) {
            ToolExecutionResult result = toolCallingManager.executeToolCalls(prompt, response);
            return call(new Prompt(result.conversationHistory(), prompt.getOptions()));
        }
        return response;
    }

    @Override
    public ChatOptions getDefaultOptions() {
        return ToolCallingChatOptions.builder().build();
    }

    // ---- helpers for writing scripts ----

    public static AssistantMessage say(String text) {
        return new AssistantMessage(text);
    }

    public static AssistantMessage toolCall(String name, String jsonArgs) {
        return new AssistantMessage("", Map.of(), List.of(new AssistantMessage.ToolCall("call-" + name, "function", name, jsonArgs)));
    }

    public static String system(Prompt p) {
        return p.getInstructions().stream()
                .filter(SystemMessage.class::isInstance)
                .map(Message::getText)
                .reduce("", (a, b) -> a + "\n" + b);
    }

    public static String lastUser(Prompt p) {
        return p.getInstructions().stream()
                .filter(UserMessage.class::isInstance)
                .map(Message::getText)
                .reduce((a, b) -> b)
                .orElse("");
    }

    public static boolean hasToolResult(Prompt p) {
        return p.getInstructions().stream().anyMatch(ToolResponseMessage.class::isInstance);
    }

    public static String lastToolResult(Prompt p) {
        return p.getInstructions().stream()
                .filter(ToolResponseMessage.class::isInstance)
                .flatMap(m -> ((ToolResponseMessage) m).getResponses().stream())
                .map(ToolResponseMessage.ToolResponse::responseData)
                .reduce((a, b) -> b)
                .orElse("");
    }
}
