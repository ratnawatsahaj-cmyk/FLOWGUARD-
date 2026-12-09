package io.flowguard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public final class PolicyDtos {
    private PolicyDtos() {}

    public record PolicyDto(
            String id,
            String name,
            String description,
            String endpoint,
            String scopeType,
            String scopeLabel,
            String userOrKeyScope,
            String ipCidr,
            String planScope,
            String algorithm,
            int maxRequests,
            String timeWindow,
            int windowSeconds,
            int burstCapacity,
            int utilization,
            long blocked24h,
            String status,
            String environment
    ) {}

    public record SavePolicyRequest(
            @NotBlank String name,
            String description,
            @NotBlank String endpoint,
            @NotBlank String scopeType,
            String scopeLabel,
            @NotBlank String userOrKeyScope,
            String ipCidr,
            String planScope,
            @NotBlank String algorithm,
            @NotNull @Min(1) @Max(1_000_000) Integer maxRequests,
            @NotBlank String timeWindow,
            @NotNull @Min(0) @Max(100_000) Integer burstCapacity,
            @NotBlank String status,
            String environment
    ) {}
}
