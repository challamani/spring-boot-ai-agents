package io.github.challamani.agents.orchestration;

/** Structured output: LangChain4j asks the model for JSON and maps it onto this record. */
public record Review(boolean approved, String feedback) {}
