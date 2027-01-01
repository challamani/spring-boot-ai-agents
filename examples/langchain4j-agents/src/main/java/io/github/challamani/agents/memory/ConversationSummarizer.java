package io.github.challamani.agents.memory;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;

/** A tiny single-purpose agent used by {@link SummarizingChatMemory}: agents can call other agents. */
public interface ConversationSummarizer {

    @SystemMessage("""
            You maintain a rolling summary of a conversation. Keep names, preferences, numbers,
            decisions and open questions. Drop small talk. Reply with the summary only, max 120 words.
            """)
    @UserMessage("""
            Existing summary:
            {{summary}}

            New messages to fold in:
            {{messages}}
            """)
    String summarize(@V("summary") String summary, @V("messages") String messages);
}
