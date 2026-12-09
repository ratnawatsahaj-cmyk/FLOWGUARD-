package io.flowguard.dto;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public final class IntelligenceIncidentDtos {
    private IntelligenceIncidentDtos() {}

    public record MicroserviceDto(
            String id,
            String name,
            String slug,
            String status,
            int cpu,
            int memory,
            int rps,
            int latencyMs,
            String errorRate,
            int pods
    ) {}

    public record ServiceFailureDto(
            String id,
            String service,
            String type,
            String detail,
            String timeUtc,
            String severity
    ) {}

    public record AnomalyDto(
            String id,
            String anomalyType,
            String severity,
            String affectedEndpoint,
            String affectedUser,
            int riskScore,
            double observedValue,
            double baselineMean,
            double baselineStdDev,
            double zScore,
            String evidence,
            String recommendedAction,
            String detectedAt
    ) {}

    public record RiskConsumerDto(
            String userId,
            int riskScore,
            String anomalyType,
            String frequency,
            String recommendedAction,
            String severity
    ) {}

    public record AiRecommendationDto(
            String id,
            String title,
            int confidence,
            String expectedImpact,
            String problem,
            String suggestedConfig,
            String targetPolicyId,
            int suggestedMaxRequests,
            int suggestedBurst,
            String status
    ) {}

    public record IncidentTimelineDto(
            String timeUtc,
            String tone,
            String message
    ) {}

    public record IncidentDto(
            String id,
            String title,
            String shortTitle,
            String severity,
            String status,
            String statusDetail,
            String service,
            String affectedServices,
            String detectedAt,
            String detectedTimeShort,
            String endpoint,
            String description,
            String aiSummary,
            String rootCause,
            List<String> remediationSteps,
            String targetPolicyId,
            List<IncidentTimelineDto> timeline
    ) {}

    public record CreateIncidentRequest(
            @NotBlank String title,
            @NotBlank String severity,
            @NotBlank String service,
            @NotBlank String endpoint,
            @NotBlank String description,
            String rootCause,
            String targetPolicyId
    ) {}

    public record UpdateIncidentStatusRequest(
            @NotBlank String status,
            String note
    ) {}
}
