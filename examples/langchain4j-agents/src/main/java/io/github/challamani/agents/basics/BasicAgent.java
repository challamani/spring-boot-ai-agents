package io.github.challamani.agents.basics;

import dev.langchain4j.service.SystemMessage;

/** Step 2: the simplest agent. An interface + AiServices = a proxy that calls the model. */
public interface BasicAgent {

    @SystemMessage("You are a concise, friendly assistant. Answer in at most three sentences.")
    String chat(String message);
}
