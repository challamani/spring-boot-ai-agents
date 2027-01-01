package io.github.challamani.agents.orchestration;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/** Has tools (KnowledgeBaseTools). Only this agent can touch the knowledge base. */
public interface ResearchAgent {

    @SystemMessage("""
            You are a researcher. For the outline you receive, call searchKnowledgeBase one or more times
            and return concise factual notes based ONLY on what the tool returned.
            """)
    @UserMessage("Topic: {{topic}}\nOutline:\n{{outline}}")
    String research(@V("topic") String topic, @V("outline") String outline);
}
