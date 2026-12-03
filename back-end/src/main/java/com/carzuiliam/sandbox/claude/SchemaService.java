package com.carzuiliam.sandbox.claude;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.JsonOutputFormat;

@Service
public class SchemaService {

    private static final Logger log = LoggerFactory.getLogger(SchemaService.class);

    private final Map<String, JsonOutputFormat.Schema> schemas;

    public SchemaService(ResourcePatternResolver resourceResolver) {
        this.schemas = loadSchemas(resourceResolver);
    }

    public JsonOutputFormat.Schema getSchema(String name) {
        return schemas.get(name);
    }

    public List<String> getSchemas() {
        return schemas.keySet().stream()
                .sorted()
                .toList();
    }

    private Map<String, JsonOutputFormat.Schema> loadSchemas(ResourcePatternResolver resourceResolver) {
        Map<String, JsonOutputFormat.Schema> contents = new HashMap<>();

        try {
            for (Resource resource : resourceResolver.getResources("classpath:schemas/*.json")) {
                JsonOutputFormat.Schema schema = parseSchema(resource);

                if (schema != null) {
                    contents.put(
                            StringUtils.stripFilenameExtension(Objects.requireNonNull(resource.getFilename())),
                            schema
                    );
                }
            }
        } catch (IOException e) {
            log.error("Failed to load schemas:", e);
            return new HashMap<>();
        }

        return contents;
    }

    private JsonOutputFormat.Schema parseSchema(Resource resource) {
        try {
            return ObjectMappers.jsonMapper().readValue(resource.getInputStream(), JsonOutputFormat.Schema.class);
        } catch (IOException e) {
            log.error("Failed to parse schema {}:", resource.getFilename(), e);
            return null;
        }
    }
}
