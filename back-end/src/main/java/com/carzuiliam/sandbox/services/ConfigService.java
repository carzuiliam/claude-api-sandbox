package com.carzuiliam.sandbox.services;

import com.carzuiliam.sandbox.claude.AgentService;
import com.carzuiliam.sandbox.claude.SchemaService;
import com.carzuiliam.sandbox.models.ChatConfig;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.annotation.SessionScope;

@Service
@SessionScope
public class ConfigService {

    private final AgentService agentService;
    private final SchemaService schemaService;

    private ChatConfig chatConfig;

    public ConfigService(AgentService agentService, SchemaService schemaService) {
        this.agentService = agentService;
        this.schemaService = schemaService;
        this.chatConfig = new ChatConfig("", "", false);
    }

    public ChatConfig getConfig() {
        return chatConfig;
    }

    // An empty name means "none"; any other name must match a loaded agent or schema.
    public void setConfig(ChatConfig chatConfig) {
        if (StringUtils.hasText(chatConfig.agentName()) && agentService.getAgent(chatConfig.agentName()) == null) {
            throw new IllegalArgumentException("Unknown agent: %s.".formatted(chatConfig.agentName()));
        }

        if (StringUtils.hasText(chatConfig.schemaName()) && schemaService.getSchema(chatConfig.schemaName()) == null) {
            throw new IllegalArgumentException("Unknown schema: %s.".formatted(chatConfig.schemaName()));
        }

        this.chatConfig = chatConfig;
    }
}
