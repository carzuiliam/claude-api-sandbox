package com.carzuiliam.sandbox.controllers;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.carzuiliam.sandbox.models.AgentInfo;
import com.carzuiliam.sandbox.services.AgentService;

@RestController
@RequestMapping("/api/agents")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @GetMapping
    public List<AgentInfo> getAgents() {
        return agentService.getAgents();
    }
}
