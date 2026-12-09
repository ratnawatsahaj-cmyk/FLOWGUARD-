package io.flowguard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;

public final class TrafficAnalyticsDtos {
    private TrafficAnalyticsDtos() {}

    public record TrafficLogDto(
            String id,
            String correlationId,
            String timestamp,
            String method,
            String endpoint,
            String userId,
            String apiKeyPrefix,
            int statusCode,
            String statusText,
            long latencyMs,
            String decision,
            String ip,
            String region,
            boolean simulated
    ) {}

    public record ChartPointDto(
            String time,
            long allowedCount,
            long blockedCount,
            double allowedRps,
            double blockedRps
    ) {}

    public record EndpointShareDto(
            String endpoint,
            long totalRequests,
            long blockedRequests,
            int sharePercent,
            double avgLatencyMs
    ) {}

    public record TopConsumerDto(
            String userId,
            String plan,
            long totalRequests,
            long blockedRequests
    ) {}

    public record OverviewMetricsDto(
            String environment,
            String timeRange,
            long totalRequests,
            long allowedRequests,
            long blockedRequests,
            double requestsPerSecond,
            double avgLatencyMs,
            long p50LatencyMs,
            long p95LatencyMs,
            long p99LatencyMs,
            double successRatePercent,
            double errorRatePercent,
            double blockedRatePercent,
            long activeUsers,
            long activeApiKeys,
            long activeIncidents,
            List<ChartPointDto> series,
            List<EndpointShareDto> endpointDistribution,
            List<TopConsumerDto> topConsumers,
            long status2xxCount,
            long status4xxCount,
            long status5xxCount
    ) {}

    public record PlanUsageDto(
            String plan,
            long requests,
            int sharePercent
    ) {}

    public record GrowthPointDto(
            String label,
            long totalRequests,
            long blockedRequests
    ) {}

    public record AnalyticsReportDto(
            String range,
            long totalVolume,
            long blockedCount,
            double blockedRatioPercent,
            long medianLatencyMs,
            double growthPercent,
            List<GrowthPointDto> bars,
            List<PlanUsageDto> planUsage
    ) {}

    public record SimulateTrafficRequest(
            String endpoint,
            String method,
            @Min(1) @Max(250) int count,
            String userId,
            String apiKey,
            boolean burstSpike
    ) {}

    public record SimulateTrafficResponse(
            int totalSent,
            int allowedCount,
            int blockedCount,
            int errorCount,
            double avgLatencyMs,
            String endpoint,
            String limiterMode,
            boolean anomaliesEvaluated
    ) {}
}
