package com.carzuiliam.sandbox.services;

import java.time.ZonedDateTime;

import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
public class ToolService {

    private final RestClient viaCepClient;

    public ToolService() {
        this.viaCepClient = RestClient.create("https://viacep.com.br/ws");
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
}
