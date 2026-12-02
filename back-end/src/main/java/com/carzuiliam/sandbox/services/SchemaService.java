package com.carzuiliam.sandbox.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class SchemaService {

    private static final Logger log = LoggerFactory.getLogger(SchemaService.class);

    private final Map<String, String> schemas;

    public SchemaService(ResourcePatternResolver resourceResolver) {
        this.schemas = loadSchemas(resourceResolver);
    }

    public String getSchema(String name) {
        return schemas.get(name);
    }

    private Map<String, String> loadSchemas(ResourcePatternResolver resourceResolver) {
        Map<String, String> contents = new HashMap<>();

        try {
            for (Resource resource : resourceResolver.getResources("classpath:schemas/*.json")) {
                contents.put(
                        StringUtils.stripFilenameExtension(Objects.requireNonNull(resource.getFilename())),
                        resource.getContentAsString(StandardCharsets.UTF_8).trim()
                );
            }
        } catch (IOException e) {
            log.error("Failed to load schemas:", e);
            return new HashMap<>();
        }

        return contents;
    }
}
