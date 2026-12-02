package com.carzuiliam.sandbox.services;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

@Service
public class ToolService {

    private final RestClient viaCepClient;
    private final JsonMapper jsonMapper;

    public ToolService(JsonMapper jsonMapper) {
        this.viaCepClient = RestClient.create("https://viacep.com.br/ws");
        this.jsonMapper = jsonMapper;
    }

    public String getLocalTime() {
        ZonedDateTime now = ZonedDateTime.now();

        return jsonMapper.writeValueAsString(new LocalTime(
                now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")),
                now.getZone().getId(),
                now.format(DateTimeFormatter.ofPattern("xxx"))));
    }

    public String searchCep(String cep) {
        return viaCepClient.get()
                .uri("/{cep}/json/", cep)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw new IllegalStateException(
                            "ViaCEP request failed with status %d.".formatted(response.getStatusCode().value()));
                })
                .body(String.class);
    }

    private record LocalTime(String localTime, String timeZone, String utcOffset) {
    }
}
