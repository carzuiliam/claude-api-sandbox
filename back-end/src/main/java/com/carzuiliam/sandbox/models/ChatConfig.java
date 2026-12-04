package com.carzuiliam.sandbox.models;

public record ChatConfig(String agentName, String schemaName, boolean streaming, boolean thinking, String effort, boolean citations) {
}
