package io.github.challamani.agents.memory;

import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Step 5b: long-term memory. Window/summary memory lives inside ONE conversation;
 * durable facts about a user live outside the chat and are read/written by the model through tools.
 * One instance per user: the model never gets to choose whose facts it touches.
 */
public class UserFactTools {

    private final Map<String, String> facts = new ConcurrentHashMap<>();

    @Tool("Stores a durable fact about the user (name, city, preference...). Use a short lowercase key.")
    public String rememberFact(
            @P("short key, e.g. 'favorite_language'") String key, @P("the value to remember") String value) {
        facts.put(key.trim().toLowerCase(), value);
        return "Stored " + key;
    }

    @Tool("Returns all durable facts stored about the user, one 'key: value' per line.")
    public String recallFacts() {
        if (facts.isEmpty()) {
            return "No facts stored yet.";
        }
        StringBuilder sb = new StringBuilder();
        new TreeMap<>(facts).forEach((k, v) -> sb.append(k).append(": ").append(v).append('\n'));
        return sb.toString();
    }

    public Map<String, String> snapshot() {
        return Map.copyOf(facts);
    }
}
