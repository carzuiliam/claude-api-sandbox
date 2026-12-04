package com.carzuiliam.sandbox.models;

import java.util.List;

public record ClaudeMessage(String role, String content, String thinking, List<ChatCitation> citations, boolean toolUsed) {
}
