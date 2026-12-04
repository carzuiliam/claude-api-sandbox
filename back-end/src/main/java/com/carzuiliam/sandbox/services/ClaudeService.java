package com.carzuiliam.sandbox.services;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.carzuiliam.sandbox.claude.AgentService;
import com.carzuiliam.sandbox.claude.FileService;
import com.carzuiliam.sandbox.claude.SchemaService;
import com.carzuiliam.sandbox.claude.ToolService;
import com.carzuiliam.sandbox.claude.UploadService;
import com.carzuiliam.sandbox.models.ChatConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.context.annotation.SessionScope;

import com.anthropic.client.AnthropicClient;
import com.anthropic.core.JsonObject;
import com.anthropic.core.JsonString;
import com.anthropic.core.ObjectMappers;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.models.messages.CitationsConfigParam;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.JsonOutputFormat;
import com.anthropic.models.messages.Message;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.MessageParam;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import com.anthropic.models.messages.TextCitationParam;
import com.anthropic.models.messages.ThinkingBlockParam;
import com.anthropic.models.messages.ThinkingConfigAdaptive;
import com.anthropic.models.messages.ThinkingConfigDisabled;
import com.anthropic.models.messages.ToolResultBlockParam;
import com.anthropic.models.messages.ToolUseBlock;
import com.anthropic.models.messages.WebSearchToolResultBlock;
import com.carzuiliam.sandbox.models.ChatCitation;
import com.carzuiliam.sandbox.models.ClaudeMessage;

@Service
@SessionScope
public class ClaudeService {

    private static final Logger log = LoggerFactory.getLogger(ClaudeService.class);

    @Value("${claude.model}")
    private String model;

    @Value("${claude.max-tokens}")
    private long maxTokens;

    private final AnthropicClient client;
    private final ConfigService configService;
    private final AgentService agentService;
    private final SchemaService schemaService;
    private final ToolService toolService;
    private final FileService fileService;
    private final UploadService uploadService;

    private final List<MessageParam> messages;

    public ClaudeService(
            AnthropicClient client,
            ConfigService configService,
            AgentService agentService,
            SchemaService schemaService,
            ToolService toolService,
            FileService fileService,
            UploadService uploadService
    ) {
        this.client = client;
        this.messages = new ArrayList<>();

        this.configService = configService;
        this.agentService = agentService;
        this.schemaService = schemaService;
        this.toolService = toolService;
        this.fileService = fileService;
        this.uploadService = uploadService;
    }

    public void reset() {
        messages.clear();
        uploadService.deleteAll();
    }

    public void sendMessage(String message, List<String> fileIds) {
        stackMessage(message, fileIds);

        Message response;

        do {
            response = client.messages().create(buildMessageParams());
        } while (runTools(response));
    }

    public void sendMessageStream(String message, List<String> fileIds, Consumer<String> onText) {
        stackMessage(message, fileIds);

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

    public boolean isToolUsedInLastTurn() {
        for (MessageParam message : messages.reversed()) {
            if (isUserTurn(message)) {
                return false;
            }

            if (message.isAssistant() && hasToolUse(message)) {
                return true;
            }
        }

        return false;
    }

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
        List<ChatCitation> citations = new ArrayList<>();
        String content = lastMessage.content().string()
                .orElseGet(() -> extractText(lastMessage.content().asContentBlockParams(), citations));
        String thinking = lastMessage.content().contentBlockParams()
                .map(this::extractThinking)
                .orElse("");

        return new ClaudeMessage(lastMessage.role().asString(), content, thinking, citations, isToolUsedInLastTurn());
    }

    // Files go before the text, as the API recommends.
    private void stackMessage(String message, List<String> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) {
            messages.add(MessageParam.ofUser(message));
            return;
        }

        boolean citations = configService.getConfig().citations();
        List<ContentBlockParam> fileBlocks = fileIds.stream()
                .map(id -> uploadService.getContentBlock(id, citations))
                .toList();

        // The API requires citations on all documents of a request or on none.
        if (fileBlocks.stream().anyMatch(ContentBlockParam::isDocument) && hasDocumentsWithCitations(!citations)) {
            throw new IllegalArgumentException("Citations changed after documents were sent; reset the conversation.");
        }

        List<ContentBlockParam> blocks = Stream.concat(
                fileBlocks.stream(),
                Stream.of(ContentBlockParam.ofText(message))
        ).toList();

        messages.add(MessageParam.ofUserOfContentBlockParams(blocks));
    }

    private MessageCreateParams buildMessageParams() {
        MessageCreateParams.Builder params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .messages(messages)
                .tools(toolService.getTools());

        ChatConfig chatConfig = configService.getConfig();
        String systemAgent = agentService.getAgent(chatConfig.agentName());
        JsonOutputFormat.Schema structuredOutput = schemaService.getSchema(chatConfig.schemaName());
        OutputConfig.Builder outputConfig = OutputConfig.builder();

        if (StringUtils.hasText(systemAgent)) {
            params.system(systemAgent);
        }

        if (chatConfig.thinking()) {
            params.thinking(ThinkingConfigAdaptive.builder()
                    .display(ThinkingConfigAdaptive.Display.SUMMARIZED)
                    .build());
        } else {
            params.thinking(ThinkingConfigDisabled.builder().build());
        }

        if (StringUtils.hasText(chatConfig.effort())) {
            outputConfig.effort(OutputConfig.Effort.of(chatConfig.effort()));
        }

        if (structuredOutput != null) {
            outputConfig.format(JsonOutputFormat.builder()
                    .schema(structuredOutput)
                    .build());
        }

        if (StringUtils.hasText(chatConfig.effort()) || structuredOutput != null) {
            params.outputConfig(outputConfig.build());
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

        message.content().stream()
                .flatMap(block -> block.webSearchToolResult().stream())
                .map(WebSearchToolResultBlock::content)
                .flatMap(content -> content.error().stream())
                .forEach(error -> log.error("Web search failed: {}.", error.errorCode()));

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

    // A user message carrying only tool results belongs to the assistant's turn.
    private boolean isUserTurn(MessageParam message) {
        return message.isUser() && message.content().contentBlockParams().stream()
                .flatMap(List::stream)
                .noneMatch(ContentBlockParam::isToolResult);
    }

    private boolean hasDocumentsWithCitations(boolean enabled) {
        return messages.stream()
                .flatMap(message -> message.content().contentBlockParams().stream())
                .flatMap(List::stream)
                .flatMap(block -> block.document().stream())
                .anyMatch(document -> isCitationsEnabled(document) == enabled);
    }

    private boolean isCitationsEnabled(DocumentBlockParam document) {
        return document.citations()
                .flatMap(CitationsConfigParam::enabled)
                .orElse(false);
    }

    private boolean hasToolUse(MessageParam message) {
        return message.content().contentBlockParams().stream()
                .flatMap(List::stream)
                .anyMatch(block -> block.isToolUse() || block.isServerToolUse());
    }

    // Appends a [n] marker after each cited text block, where n is the citation's position in the list.
    private String extractText(List<ContentBlockParam> blocks, List<ChatCitation> citations) {
        StringBuilder content = new StringBuilder();
        List<TextBlockParam> textBlocks = blocks.stream()
                .flatMap(block -> block.text().stream())
                .toList();

        for (TextBlockParam block : textBlocks) {
            content.append(block.text());

            block.citations().stream()
                    .flatMap(List::stream)
                    .map(this::toCitation)
                    .filter(Objects::nonNull)
                    .distinct()
                    .map(citation -> getCitationNumber(citation, citations))
                    .forEach(number -> content.append("[%d]".formatted(number)));
        }

        return content.toString();
    }

    private String extractThinking(List<ContentBlockParam> blocks) {
        return blocks.stream()
                .flatMap(block -> block.thinking().stream())
                .map(ThinkingBlockParam::thinking)
                .collect(Collectors.joining("\n\n"));
    }

    private int getCitationNumber(ChatCitation citation, List<ChatCitation> citations) {
        if (!citations.contains(citation)) {
            citations.add(citation);
        }

        return citations.indexOf(citation) + 1;
    }

    private ChatCitation toCitation(TextCitationParam citation) {
        return citation.pageLocation()
                .map(page -> new ChatCitation("%s, p. %d".formatted(
                        getDocumentTitle(page.documentTitle(), page.documentIndex()),
                        page.startPageNumber()), null))
                .or(() -> citation.charLocation()
                        .map(chars -> new ChatCitation(getDocumentTitle(chars.documentTitle(), chars.documentIndex()), null)))
                .or(() -> citation.contentBlockLocation()
                        .map(block -> new ChatCitation(getDocumentTitle(block.documentTitle(), block.documentIndex()), null)))
                .or(() -> citation.webSearchResultLocation()
                        .map(web -> new ChatCitation(web.title().orElse(web.url()), web.url())))
                .or(() -> citation.searchResultLocation()
                        .map(result -> new ChatCitation(result.title().orElse(result.source()), result.source())))
                .orElse(null);
    }

    private String getDocumentTitle(Optional<String> title, long index) {
        return title.orElse("Document %d".formatted(index + 1));
    }
}
