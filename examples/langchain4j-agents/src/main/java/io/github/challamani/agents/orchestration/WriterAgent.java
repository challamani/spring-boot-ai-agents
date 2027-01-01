package io.github.challamani.agents.orchestration;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

public interface WriterAgent {

    @SystemMessage("You are a technical writer. Write a short article (max 200 words) using ONLY the notes provided.")
    @UserMessage("""
            Topic: {{topic}}
            Outline:
            {{outline}}
            Notes:
            {{notes}}
            Reviewer feedback to address (may be empty):
            {{feedback}}
            """)
    String write(
            @V("topic") String topic,
            @V("outline") String outline,
            @V("notes") String notes,
            @V("feedback") String feedback);
}
