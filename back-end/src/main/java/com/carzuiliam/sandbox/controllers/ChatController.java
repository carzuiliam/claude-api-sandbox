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

import com.carzuiliam.sandbox.models.ClaudeMessage;
import com.carzuiliam.sandbox.models.UserMessage;
import com.carzuiliam.sandbox.services.ClaudeService;

import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);

    private final ClaudeService claudeService;

    public ChatController(ClaudeService claudeService) {
        this.claudeService = claudeService;
    }

    @PostMapping(value = "/messages")
    public ClaudeMessage sendMessage(@RequestBody UserMessage userMessage) {
        claudeService.sendMessage(userMessage.message(), userMessage.fileIds());

        return claudeService.getLastMessage();
    }

    @PostMapping(value = "/messages/stream")
    public void sendMessageStream(@RequestBody UserMessage userMessage, HttpServletResponse response) throws IOException {
        response.setContentType(MediaType.TEXT_PLAIN_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        OutputStream output = response.getOutputStream();

        claudeService.sendMessageStream(userMessage.message(), userMessage.fileIds(), text -> writeChunk(output, text));
    }

    @GetMapping(value = "/messages", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<String> getMessages() {
        return ResponseEntity.ofNullable(claudeService.getMessagesJson());
    }

    @GetMapping(value = "/last-message")
    public ResponseEntity<ClaudeMessage> getLastMessage() {
        return ResponseEntity.ofNullable(claudeService.getLastMessage());
    }

    @DeleteMapping
    public ResponseEntity<Void> reset() {
        claudeService.reset();
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleInvalidMessage(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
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
