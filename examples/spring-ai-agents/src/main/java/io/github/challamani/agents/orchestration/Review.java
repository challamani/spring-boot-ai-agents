package io.github.challamani.agents.orchestration;

/** Structured output: {@code .entity(Review.class)} asks the model for JSON and maps it onto this record. */
public record Review(boolean approved, String feedback) {}
