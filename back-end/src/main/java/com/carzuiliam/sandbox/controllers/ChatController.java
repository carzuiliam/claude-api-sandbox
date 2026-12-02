package com.carzuiliam.sandbox.controllers;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anthropic.errors.AnthropicServiceException;
import com.carzuiliam.sandbox.models.ChatRequest;
import com.carzuiliam.sandbox.models.ClaudeMessage;
import com.carzuiliam.sandbox.services.AgentService;
import com.carzuiliam.sandbox.services.ClaudeService;

import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final ClaudeService claudeService;
    private final AgentService agentService;

    public ChatController(ClaudeService claudeService, AgentService agentService) {
        this.claudeService = claudeService;
        this.agentService = agentService;
    }

    @PostMapping("/messages")
    public ClaudeMessage sendMessage(@RequestBody ChatRequest request) {
        configure(request);
        claudeService.sendMessage(request.message());

        return claudeService.getLastMessage();
    }

    // Streams on the request thread, since the session-scoped service is not reachable from async threads.
    @PostMapping("/messages/stream")
    public void sendMessageStream(@RequestBody ChatRequest request, HttpServletResponse response) throws IOException {
        configure(request);
        response.setContentType(MediaType.TEXT_PLAIN_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        OutputStream output = response.getOutputStream();

        claudeService.sendMessageStream(request.message(), text -> writeChunk(output, text));
    }

    @GetMapping(value = "/messages", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getMessages() {
        return ResponseEntity.ofNullable(claudeService.getMessagesJson());
    }

    @GetMapping("/last-message")
    public ResponseEntity<ClaudeMessage> getLastMessage() {
        return ResponseEntity.ofNullable(claudeService.getLastMessage());
    }

    @DeleteMapping
    public ResponseEntity<Void> reset() {
        claudeService.reset();

        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(AnthropicServiceException.class)
    public ProblemDetail handleAnthropicError(AnthropicServiceException e) {
        log.error("Claude API request failed:", e);

        HttpStatus status = HttpStatus.resolve(e.statusCode());

        return ProblemDetail.forStatusAndDetail(
                status != null ? status : HttpStatus.BAD_GATEWAY,
                e.apiMessage().orElse(e.getMessage()));
    }

    private void configure(ChatRequest request) {
        claudeService.setSystemAgent(agentService.getAgent(request.agentName()));
        claudeService.setStructuredOutput(request.useAgentSchema() ? agentService.getSchema(request.agentName()) : null);
    }

    private void writeChunk(OutputStream output, String text) {
        try {
            output.write(text.getBytes(StandardCharsets.UTF_8));
            output.flush();
        } catch (IOException e) {
            log.error("Failed to write stream chunk:", e);

            throw new UncheckedIOException(e);
        }
    }
}
