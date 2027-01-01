package io.github.challamani.agents.orchestration;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/** Routing = one cheap classification call that returns an enum. */
public interface RouterAgent {

    @SystemMessage("""
            Classify the user message into exactly one intent:
            ORDER_SUPPORT - questions about orders, shipping, delivery.
            ARTICLE - requests to write or explain a topic as an article.
            SMALL_TALK - anything else.
            """)
    @UserMessage("{{it}}")
    Intent classify(String message);
}
