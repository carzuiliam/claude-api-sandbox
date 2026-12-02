package com.carzuiliam.sandbox.handlers;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.anthropic.errors.AnthropicServiceException;

@RestControllerAdvice
public class AnthropicExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(AnthropicExceptionHandler.class);

    @ExceptionHandler(AnthropicServiceException.class)
    public ProblemDetail handleAnthropicError(AnthropicServiceException e) {
        log.error("Claude API request failed:", e);

        HttpStatus status = HttpStatus.resolve(e.statusCode());

        return ProblemDetail.forStatusAndDetail(
                status != null ? status : HttpStatus.BAD_GATEWAY,
                e.apiMessage().orElse(e.getMessage())
        );
    }
}
