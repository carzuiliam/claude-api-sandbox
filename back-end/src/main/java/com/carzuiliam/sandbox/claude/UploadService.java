package com.carzuiliam.sandbox.claude;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.context.annotation.SessionScope;
import org.springframework.web.multipart.MultipartFile;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.MultipartField;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.files.FileMetadata;
import com.anthropic.models.files.FileUploadParams;
import com.anthropic.models.messages.CitationsConfigParam;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.FileDocumentSource;
import com.anthropic.models.messages.FileImageSource;
import com.carzuiliam.sandbox.models.UploadedFile;

@Service
@SessionScope
public class UploadService {

    private static final Logger log = LoggerFactory.getLogger(UploadService.class);

    private final AnthropicClient client;
    private final Map<String, UploadedFile> uploads;

    private static final Set<String> SUPPORTED_TYPES = Set.of(
            "application/pdf",
            "text/plain",
            "image/jpeg",
            "image/png",
            "image/gif",
            "image/webp"
    );

    public UploadService(AnthropicClient client) {
        this.client = client;
        this.uploads = new LinkedHashMap<>();
    }

    public UploadedFile upload(MultipartFile file) {
        if (!SUPPORTED_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException("Unsupported file type: %s.".formatted(file.getContentType()));
        }

        try (InputStream content = file.getInputStream()) {
            FileMetadata metadata = client.files().upload(FileUploadParams.builder()
                    .file(MultipartField.<InputStream>builder()
                            .value(content)
                            .filename(Objects.requireNonNullElse(file.getOriginalFilename(), "upload"))
                            .contentType(Objects.requireNonNull(file.getContentType()))
                            .build())
                    .build()
            );
            UploadedFile upload = new UploadedFile(
                    metadata.id(),
                    metadata.filename(),
                    metadata.mimeType(),
                    metadata.sizeBytes()
            );

            uploads.put(upload.id(), upload);

            return upload;
        } catch (IOException e) {
            log.error("Failed to read the uploaded file:", e);

            return null;
        }
    }

    public void delete(String id) {
        if (!uploads.containsKey(id)) {
            throw new IllegalArgumentException("Unknown file: %s.".formatted(id));
        }

        client.files().delete(id);
        uploads.remove(id);
    }

    public void deleteAll() {
        for (String id : uploads.keySet()) {
            try {
                client.files().delete(id);
            } catch (AnthropicServiceException e) {
                log.error("Failed to delete file {}:", id, e);
            }
        }

        uploads.clear();
    }

    public ContentBlockParam getContentBlock(String id, boolean citations) {
        UploadedFile upload = uploads.get(id);

        if (upload == null) {
            throw new IllegalArgumentException("Unknown file: %s.".formatted(id));
        }

        if (upload.mimeType().startsWith("image/")) {
            return ContentBlockParam.ofImage(FileImageSource.builder().fileId(id).build());
        }

        return ContentBlockParam.ofDocument(DocumentBlockParam.builder()
                .source(FileDocumentSource.builder().fileId(id).build())
                .title(upload.filename())
                .citations(CitationsConfigParam.builder().enabled(citations).build())
                .build());
    }
}
