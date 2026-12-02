package com.carzuiliam.sandbox.models;

public record ChatRequest(String message, String agentName, boolean useAgentSchema) {
}
