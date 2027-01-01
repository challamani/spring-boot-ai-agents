package io.github.challamani.agents.memory;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

/** Step 4: same idea as BasicAgent, but every call carries a @MemoryId so each user gets their own history. */
public interface MemoryAgent {

    @SystemMessage("You are a helpful assistant. Use the conversation so far to answer follow-up questions.")
    String chat(@MemoryId String sessionId, @UserMessage String message);
}
