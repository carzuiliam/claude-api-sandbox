package com.carzuiliam.sandbox.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.carzuiliam.sandbox.claude.SchemaService;

@RestController
@RequestMapping("/api/schemas")
public class SchemaController {

    private final SchemaService schemaService;

    public SchemaController(SchemaService schemaService) {
        this.schemaService = schemaService;
    }

    @GetMapping
    public List<String> getSchemas() {
        return schemaService.getSchemas();
    }
}
