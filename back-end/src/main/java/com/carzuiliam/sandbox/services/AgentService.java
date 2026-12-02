package com.carzuiliam.sandbox.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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

import com.carzuiliam.sandbox.models.AgentInfo;

@Service
public class AgentService {

    private final Map<String, String> agents;
    private final Map<String, String> schemas;

    public AgentService(ResourcePatternResolver resourceResolver) {
        this.agents = loadResources(resourceResolver, "classpath:agents/*.md");
        this.schemas = loadResources(resourceResolver, "classpath:schemas/*.json");
    }

    public List<AgentInfo> getAgents() {
        return agents.keySet().stream()
                .sorted()
                .map(name -> new AgentInfo(name, schemas.containsKey(name)))
                .toList();
    }

    public String getAgent(String name) {
        return agents.get(name);
    }

    public String getSchema(String name) {
        return schemas.get(name);
    }

    // Maps each file name (without extension) to its content.
    private Map<String, String> loadResources(ResourcePatternResolver resourceResolver, String pattern) {
        Map<String, String> contents = new HashMap<>();

        try {
            for (Resource resource : resourceResolver.getResources(pattern)) {
                contents.put(
                        StringUtils.stripFilenameExtension(Objects.requireNonNull(resource.getFilename())),
                        resource.getContentAsString(StandardCharsets.UTF_8).trim());
            }
        } catch (IOException e) {
            LOGGER.error("Failed to load resources from {}:", pattern, e);

            return new HashMap<>();
        }

        return contents;
    }

    private static final Logger LOGGER = LoggerFactory.getLogger(AgentService.class);
}
