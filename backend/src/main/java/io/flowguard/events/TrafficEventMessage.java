package io.flowguard.events;

import java.time.Instant;

public record TrafficEventMessage(
        String requestId,
        String correlationId,
        String userId,
        String apiKeyPrefix,
        String endpoint,
        Instant timestamp,
        String httpMethod,
        int httpStatus,
        String statusText,
        long latencyMs,
        String decision,
        String algorithm,
        String policyCode,
        String serviceId,
        String clientIp,
        String region,
        String environment,
        String planCode,
        boolean simulated
) {}
