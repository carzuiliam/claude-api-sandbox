package com.carzuiliam.sandbox.models;

import java.util.List;

public record UserMessage(String message, List<String> fileIds) {
}
