package io.github.challamani.agents.orchestration;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface PlannerAgent {

    @SystemMessage("You are a planner. Produce a short outline (3 to 5 bullet points) for an article. Bullets only.")
    @UserMessage("Topic: {{topic}}")
    String outline(@V("topic") String topic);
}
