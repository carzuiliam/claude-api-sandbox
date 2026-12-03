package com.carzuiliam.sandbox.claude;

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

@Service
public class AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentService.class);

    private final Map<String, String> agents;

    public AgentService(ResourcePatternResolver resourceResolver) {
        this.agents = loadAgents(resourceResolver);
    }

    public String getAgent(String name) {
        return agents.get(name);
    }

    public List<String> getAgents() {
        return agents.keySet().stream()
                .sorted()
                .toList();
    }

    private Map<String, String> loadAgents(ResourcePatternResolver resourceResolver) {
        Map<String, String> contents = new HashMap<>();

        try {
            for (Resource resource : resourceResolver.getResources("classpath:agents/*.md")) {
                contents.put(
                        StringUtils.stripFilenameExtension(Objects.requireNonNull(resource.getFilename())),
                        resource.getContentAsString(StandardCharsets.UTF_8).trim()
                );
            }
        } catch (IOException e) {
            log.error("Failed to load agents:", e);
            return new HashMap<>();
        }

        return contents;
    }
}
