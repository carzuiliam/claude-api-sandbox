package com.carzuiliam.sandbox.claude;

import java.io.IOException;
import java.time.ZonedDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ResourceLoader;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.anthropic.core.ObjectMappers;
import com.anthropic.models.messages.ToolUnion;
import com.fasterxml.jackson.core.type.TypeReference;

@Service
public class ToolService {

    private static final Logger log = LoggerFactory.getLogger(ToolService.class);

    private final List<ToolUnion> tools;
    private final RestClient viaCepClient;

    public ToolService(ResourceLoader resourceLoader) {
        this.viaCepClient = RestClient.create("https://viacep.com.br/ws");
        this.tools = loadTools(resourceLoader);
    }

    public List<ToolUnion> getTools() {
        return tools;
    }

    public String getLocalTime() {
        return ZonedDateTime.now().toString();
    }

    public String searchCep(String cep) {
        return viaCepClient.get()
                .uri("/{cep}/json/", cep)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (_, response) -> {
                    throw new IllegalStateException(
                            "ViaCEP request failed with status %d.".formatted(response.getStatusCode().value())
                    );
                })
                .body(String.class);
    }

    private List<ToolUnion> loadTools(ResourceLoader resourceLoader) {
        try {
            return ObjectMappers.jsonMapper()
                    .readValue(
                            resourceLoader.getResource("classpath:tools/tool-schema.json").getInputStream(),
                            new TypeReference<>() { }
                    );
        } catch (IOException e) {
            log.error("Failed to load tool schema:", e);
            return List.of();
        }
    }
}
