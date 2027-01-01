package io.github.challamani.agents.tools;

import dev.langchain4j.service.SystemMessage;

public interface SupportAgent {

    @SystemMessage("""
            You are an order-support agent. Use the provided tools to look up real data.
            Never invent order ids, statuses or dates. If a tool reports an error, explain it briefly.
            """)
    String chat(String message);
}
