package com.carzuiliam.sandbox.services;

import com.carzuiliam.sandbox.claude.AgentService;
import com.carzuiliam.sandbox.claude.SchemaService;
import java.util.Set;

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

    private static final Set<String> EFFORTS = Set.of("low", "medium", "high", "xhigh", "max");
    private static final Set<String> EFFORTS_REQUIRING_THINKING = Set.of("xhigh", "max");

    public ConfigService(AgentService agentService, SchemaService schemaService) {
        this.agentService = agentService;
        this.schemaService = schemaService;
        this.chatConfig = new ChatConfig("", "", false, true, "", false);
    }

    public ChatConfig getConfig() {
        return chatConfig;
    }

    // An empty name or effort means "none"; any other name must match a loaded agent or schema.
    public void setConfig(ChatConfig chatConfig) {
        if (StringUtils.hasText(chatConfig.agentName()) && agentService.getAgent(chatConfig.agentName()) == null) {
            throw new IllegalArgumentException("Unknown agent: %s.".formatted(chatConfig.agentName()));
        }

        if (StringUtils.hasText(chatConfig.schemaName()) && schemaService.getSchema(chatConfig.schemaName()) == null) {
            throw new IllegalArgumentException("Unknown schema: %s.".formatted(chatConfig.schemaName()));
        }

        if (StringUtils.hasText(chatConfig.effort()) && !EFFORTS.contains(chatConfig.effort())) {
            throw new IllegalArgumentException("Unknown effort: %s.".formatted(chatConfig.effort()));
        }

        if (!chatConfig.thinking() && StringUtils.hasText(chatConfig.effort())
                && EFFORTS_REQUIRING_THINKING.contains(chatConfig.effort())) {
            throw new IllegalArgumentException("Effort %s requires thinking.".formatted(chatConfig.effort()));
        }

        if (chatConfig.citations() && StringUtils.hasText(chatConfig.schemaName())) {
            throw new IllegalArgumentException("Citations can't be used with a schema.");
        }

        this.chatConfig = chatConfig;
    }
}
