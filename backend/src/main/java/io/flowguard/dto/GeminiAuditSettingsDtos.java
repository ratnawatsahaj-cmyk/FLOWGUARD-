package io.flowguard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public final class GeminiAuditSettingsDtos {
    private GeminiAuditSettingsDtos() {}

    public record ChatHistoryTurn(String role, String text) {}

    public record GeminiChatRequest(
            @NotBlank @Size(max = 2000) String message,
            List<ChatHistoryTurn> history,
            String environment,
            String timeRange
    ) {}

    public record GeminiRecommendationDto(
            String title,
            String description,
            String targetPolicyName,
            int suggestedMaxRequests,
            int suggestedBurst
    ) {}

    public record GeminiChatResponse(
            List<String> toolsUsed,
            String monitoringData,
            String systemInfo,
            String analysis,
            GeminiRecommendationDto recommendation,
            boolean geminiLive
    ) {}

    public record AuditLogDto(
            String id,
            String timestamp,
            String actor,
            String action,
            String category,
            String resource,
            String ipAddress,
            String status
    ) {}

    public record AuditPageDto(
            List<AuditLogDto> items,
            long totalElements,
            int page,
            int totalPages
    ) {}

    public record WorkspaceSettingsDto(
            String platformName,
            String timezone,
            String orgSlug,
            boolean enforceHardwareMfa,
            boolean maskSecrets,
            boolean pagerDutyWebhook,
            boolean slackAlerts,
            int redisSyncIntervalMs,
            boolean requireAdminApprovalForAi,
            int anomalySensitivity
    ) {}

    public record SystemStatusDto(
            String status,
            String activeProfile,
            boolean databaseUp,
            boolean redisUp,
            boolean kafkaEnabled,
            boolean kafkaUp,
            boolean geminiConfigured,
            String limiterMode,
            String eventPipelineMode,
            boolean demoModeEnabled
    ) {}
}
