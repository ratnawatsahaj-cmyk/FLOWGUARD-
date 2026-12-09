package io.flowguard.controller;

import io.flowguard.dto.ApiKeyDtos.*;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.ApiKeyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/api-keys")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    public ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @GetMapping
    public List<ApiKeyDto> list(Authentication auth) {
        return apiKeyService.listForActor(auth.getName());
    }

    @PostMapping
    public ResponseEntity<CreateApiKeyResponse> create(
            @Valid @RequestBody CreateApiKeyRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(apiKeyService.createKey(request, auth.getName(), ClientIpResolver.resolve(httpReq)));
    }

    @PostMapping("/{keyCode}/rotate")
    @PreAuthorize("hasRole('ADMIN')")
    public CreateApiKeyResponse rotate(
            @PathVariable String keyCode,
            Authentication auth,
            HttpServletRequest httpReq) {
        return apiKeyService.rotateKey(keyCode, auth.getName(), ClientIpResolver.resolve(httpReq));
    }

    @PostMapping("/{keyCode}/revoke")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiKeyDto revoke(
            @PathVariable String keyCode,
            Authentication auth,
            HttpServletRequest httpReq) {
        return apiKeyService.revokeKey(keyCode, auth.getName(), ClientIpResolver.resolve(httpReq));
    }
}
