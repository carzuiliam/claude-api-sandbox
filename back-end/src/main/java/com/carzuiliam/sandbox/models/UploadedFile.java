package com.carzuiliam.sandbox.models;

public record UploadedFile(String id, String filename, String mimeType, long sizeBytes) {
}
