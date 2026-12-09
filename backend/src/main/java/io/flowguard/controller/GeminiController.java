package io.flowguard.controller;

import io.flowguard.dto.GeminiAuditSettingsDtos.GeminiChatRequest;
import io.flowguard.dto.GeminiAuditSettingsDtos.GeminiChatResponse;
import io.flowguard.service.GeminiAssistantService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/gemini")
public class GeminiController {

    private final GeminiAssistantService geminiService;

    public GeminiController(GeminiAssistantService geminiService) {
        this.geminiService = geminiService;
    }

    @PostMapping("/chat")
    public GeminiChatResponse chat(@Valid @RequestBody GeminiChatRequest request) {
        return geminiService.chat(request);
    }
}
