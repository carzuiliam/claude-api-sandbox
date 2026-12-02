package com.carzuiliam.sandbox.services;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.annotation.SessionScope;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonObject;
import com.anthropic.core.JsonString;
import com.anthropic.core.ObjectMappers;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUnion;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.WebSearchToolResultBlock;
import com.carzuiliam.sandbox.models.ClaudeMessage;
import com.fasterxml.jackson.core.type.TypeReference;

@Service
@SessionScope
public class ClaudeService {

    private static final Logger log = LoggerFactory.getLogger(ClaudeService.class);

    // Required params
    private final AnthropicClient client;
    private final String model;
    private final long maxTokens;
    private final List<MessageParam> messages;
    private final List<ToolUnion> tools;

    // Optional params
    private String systemAgent;
    private JsonOutputFormat.Schema structuredOutput;

    // Internal params
    private final ToolService toolService;
    private final FileService fileService;

    public ClaudeService(
            AnthropicClient client,
            ToolService toolService,
            FileService fileService,
            @Value("${claude.model}") String model,
            @Value("${claude.max-tokens}") long maxTokens,
            @Value("classpath:tools/tool-schema.json") Resource toolSchema
    ) {
        this.client = client;
        this.model = model;
        this.maxTokens = maxTokens;
        this.messages = new ArrayList<>();
        this.tools = loadTools(toolSchema);

        this.systemAgent = null;
        this.structuredOutput = null;

        this.toolService = toolService;
        this.fileService = fileService;
    }

    public void setSystemAgent(String systemAgent) {
        this.systemAgent = systemAgent;
    }

    public void setStructuredOutput(String structuredOutput) {
        this.structuredOutput = StringUtils.hasText(structuredOutput) ? parseSchema(structuredOutput) : null;
    }

    public void reset() {
        messages.clear();
        systemAgent = null;
        structuredOutput = null;
    }

    public void sendMessage(String message) {
        stackMessage(message);

        Message response;

        do {
            response = client.messages().create(buildMessageParams());
        } while (runTools(response));
    }

    public void sendMessageStream(String message, Consumer<String> onText) {
        stackMessage(message);

        Message response;

        do {
            MessageAccumulator accumulator = MessageAccumulator.create();

            try (StreamResponse<RawMessageStreamEvent> stream = client.messages().createStreaming(buildMessageParams())) {
                stream.stream()
                        .peek(accumulator::accumulate)
                        .flatMap(event -> event.contentBlockDelta().stream())
                        .flatMap(event -> event.delta().text().stream())
                        .forEach(delta -> onText.accept(delta.text()));
            }

            response = accumulator.message();
        } while (runTools(response));
    }

    // Checks the turn since the last user prompt (tool results are user messages with block content).
    public boolean isToolUsedInLastTurn() {
        for (MessageParam message : messages.reversed()) {
            if (message.isUser() && message.content().isString()) {
                return false;
            }

            if (message.isAssistant() && hasToolUse(message)) {
                return true;
            }
        }

        return false;
    }

    // Serializes with the SDK mapper, since the app's Jackson can't read the SDK models.
    public String getMessagesJson() {
        try {
            return ObjectMappers.jsonMapper().writeValueAsString(messages);
        } catch (IOException e) {
            log.error("Failed to serialize the messages:", e);

            return null;
        }
    }

    public ClaudeMessage getLastMessage() {
        if (messages.isEmpty()) {
            return null;
        }

        MessageParam lastMessage = messages.getLast();
        String content = lastMessage.content().string()
                .orElseGet(() -> extractText(lastMessage.content().asContentBlockParams()));

        return new ClaudeMessage(lastMessage.role().asString(), content, isToolUsedInLastTurn());
    }

    private void stackMessage(String message) {
        messages.add(MessageParam.ofUser(message));
    }

    private MessageCreateParams buildMessageParams() {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .messages(messages)
                .tools(tools);

        if (StringUtils.hasText(systemAgent)) {
            params.system(systemAgent);
        }

        if (structuredOutput != null) {
            params.outputConfig(OutputConfig.builder()
                    .format(JsonOutputFormat.builder()
                            .schema(structuredOutput)
                            .build())
                    .build());
        }

        return params.build();
    }

    private ContentBlockParam runTool(ToolUseBlock block) {
        try {
            String content = switch (block.name()) {
                case "search_cep" -> toolService.searchCep(getStringInput(block, "cep"));
                case "get_local_time" -> toolService.getLocalTime();
                case "str_replace_based_edit_tool" -> fileService.runEditorCommand(block._input());
                default -> throw new IllegalArgumentException("Unknown tool: %s.".formatted(block.name()));
            };

            return ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
                    .toolUseId(block.id())
                    .content(content)
                    .build());
        } catch (Exception e) {
            log.error("Failed to run tool {}:", block.name(), e);

            return ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
                    .toolUseId(block.id())
                    .content(Objects.toString(e.getMessage(), e.toString()))
                    .isError(true)
                    .build());
        }
    }

    private String getStringInput(ToolUseBlock block, String name) {
        if (block._input() instanceof JsonObject input && input.values().get(name) instanceof JsonString value) {
            return value.value();
        }

        throw new IllegalArgumentException("Missing string input: %s.".formatted(name));
    }

    private boolean runTools(Message message) {
        messages.add(message.toParam());

        // Server tool errors (e.g. web search) come back as a result block with an error instead of a result list.
        message.content().stream()
                .flatMap(block -> block.webSearchToolResult().stream())
                .map(WebSearchToolResultBlock::content)
                .flatMap(content -> content.error().stream())
                .forEach(error -> log.error("Web search failed: {}.", error.errorCode()));

        // Long server tool turns (e.g. several web searches) may pause; resending the conversation resumes them.
        if (message.stopReason().filter(StopReason.PAUSE_TURN::equals).isPresent()) {
            return true;
        }

        if (message.stopReason().filter(StopReason.TOOL_USE::equals).isEmpty()) {
            return false;
        }

        List<ContentBlockParam> results = message.content().parallelStream()
                .flatMap(block -> block.toolUse().stream())
                .map(this::runTool)
                .toList();

        messages.add(MessageParam.ofUserOfContentBlockParams(results));

        return true;
    }

    private boolean hasToolUse(MessageParam message) {
        return message.content().contentBlockParams().stream()
                .flatMap(List::stream)
                .anyMatch(block -> block.isToolUse() || block.isServerToolUse());
    }

    private String extractText(List<ContentBlockParam> blocks) {
        return blocks.stream()
                .flatMap(block -> block.text().stream())
                .map(TextBlockParam::text)
                .collect(Collectors.joining());
    }

    private List<ToolUnion> loadTools(Resource toolSchema) {
        try {
            // ToolUnion picks the variant by shape, so custom, text editor and web search tools load from the same file.
            return ObjectMappers.jsonMapper()
                    .readValue(toolSchema.getInputStream(), new TypeReference<List<ToolUnion>>() {
                    });
        } catch (IOException e) {
            log.error("Failed to load tool schema:", e);

            return List.of();
        }
    }

    private JsonOutputFormat.Schema parseSchema(String schema) {
        try {
            return ObjectMappers.jsonMapper().readValue(schema, JsonOutputFormat.Schema.class);
        } catch (IOException e) {
            log.error("Failed to parse structured output schema:", e);

            return null;
        }
    }
}
