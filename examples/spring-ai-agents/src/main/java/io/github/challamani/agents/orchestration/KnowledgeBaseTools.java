package io.github.challamani.agents.orchestration;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/** A deterministic stand-in for a real RAG source, so the example is testable offline. */
@Component
public class KnowledgeBaseTools {

    private final Map<String, String> docs = Map.of(
            "memory", "Chat memory keeps earlier messages so the model can answer follow-ups. Window memory keeps the last N messages; summarising memory compresses older messages.",
            "tools", "Tools let a model call your Java methods. The model returns a tool request, the framework runs the method and sends the result back.",
            "orchestration", "Orchestration coordinates several specialised agents: a planner, researcher, writer and reviewer, plus routing and retry loops owned by plain Java code.",
            "ollama", "Ollama runs open-weight LLMs locally and exposes an HTTP API on port 11434. Models such as llama3.2 support tool calling.");

    @Tool(description = "Searches the internal knowledge base. Returns matching snippets, or a message if nothing matches.")
    public List<String> searchKnowledgeBase(@ToolParam(description = "one or two keywords, e.g. 'memory'") String query) {
        String q = query == null ? "" : query.toLowerCase(Locale.ROOT);
        List<String> hits = docs.entrySet().stream()
                .filter(e -> q.contains(e.getKey()) || e.getValue().toLowerCase(Locale.ROOT).contains(q))
                .map(Map.Entry::getValue)
                .toList();
        return hits.isEmpty() ? List.of("No results for '" + query + "'.") : hits;
    }
}
