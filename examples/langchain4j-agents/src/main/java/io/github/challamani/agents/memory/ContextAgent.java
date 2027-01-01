package io.github.challamani.agents.memory;

import dev.langchain4j.service.SystemMessage;

public interface ContextAgent {

    @SystemMessage("""
            You are a personal assistant with two kinds of memory.
            1) The conversation history (older parts may be condensed into a summary).
            2) Durable facts, accessible ONLY through the tools rememberFact and recallFacts.
            When the user tells you something worth keeping across sessions, call rememberFact.
            When asked about the user personally, call recallFacts before answering.
            """)
    String chat(String message);
}
