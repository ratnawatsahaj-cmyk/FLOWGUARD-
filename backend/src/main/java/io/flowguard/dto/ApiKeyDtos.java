package io.flowguard.dto;

import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public final class ApiKeyDtos {
    private ApiKeyDtos() {}

    public record ApiKeyDto(
            String id,
            String name,
            String maskedPrefix,
            String associatedUser,
            String createdAt,
            String lastUsed,
            String permissions,
            long usage24h,
            String status,
            Instant expiresAt
    ) {}

    public record CreateApiKeyRequest(
            @NotBlank String name,
            String userId,
            String permissions,
            Integer expiresInDays
    ) {}

    public record CreateApiKeyResponse(
            ApiKeyDto key,
            String rawSecret
    ) {}
}
