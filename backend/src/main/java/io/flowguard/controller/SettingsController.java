package io.flowguard.controller;

import io.flowguard.dto.GeminiAuditSettingsDtos.WorkspaceSettingsDto;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.SettingsService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public WorkspaceSettingsDto get() {
        return settingsService.getSettings();
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public WorkspaceSettingsDto update(
            @RequestBody WorkspaceSettingsDto request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return settingsService.updateSettings(request, auth.getName(), ClientIpResolver.resolve(httpReq));
    }
}
