package io.flowguard.service;

import io.flowguard.domain.entity.*;
import io.flowguard.dto.TrafficAnalyticsDtos.*;
import io.flowguard.repository.*;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnalyticsService {

    private static final DateTimeFormatter LOG_TS_FMT = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter BUCKET_FMT = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneOffset.UTC);

    private final TrafficEventRepository trafficRepository;
    private final AnalyticsBucketRepository bucketRepository;
    private final AppUserRepository userRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final IncidentRepository incidentRepository;

    public AnalyticsService(
            TrafficEventRepository trafficRepository,
            AnalyticsBucketRepository bucketRepository,
            AppUserRepository userRepository,
            ApiKeyRepository apiKeyRepository,
            IncidentRepository incidentRepository) {
        this.trafficRepository = trafficRepository;
        this.bucketRepository = bucketRepository;
        this.userRepository = userRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.incidentRepository = incidentRepository;
    }

    @Transactional(readOnly = true)
    public List<TrafficLogDto> recentLogs(String environment, String endpoint, String userId, String keyPrefix, int limit) {
        String env = (environment == null || environment.isBlank()) ? "Production" : environment;
        int safeLimit = Math.min(200, Math.max(1, limit));
        return trafficRepository.findByEnvironmentOrderByOccurredAtDesc(env, PageRequest.of(0, safeLimit)).stream()
                .filter(e -> endpoint == null || endpoint.isBlank() || e.getEndpoint().equals(endpoint))
                .filter(e -> userId == null || userId.isBlank() || e.getUserCode().equals(userId))
                .filter(e -> keyPrefix == null || keyPrefix.isBlank() || e.getApiKeyPrefix().startsWith(keyPrefix))
                .map(e -> new TrafficLogDto(
                        e.getRequestId(),
                        e.getCorrelationId(),
                        LOG_TS_FMT.format(e.getOccurredAt()),
                        e.getHttpMethod(),
                        e.getEndpoint(),
                        e.getUserCode(),
                        e.getApiKeyPrefix(),
                        e.getHttpStatus(),
                        e.getStatusText(),
                        e.getLatencyMs(),
                        e.getDecision().name(),
                        e.getClientIp(),
                        e.getRegion(),
                        e.isSimulated()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public OverviewMetricsDto getOverview(String environment, String timeRange) {
        String env = (environment == null || environment.isBlank()) ? "Production" : environment;
        String range = (timeRange == null || timeRange.isBlank()) ? "Last 24h" : timeRange;
        Duration window = parseDuration(range);
        Instant since = Instant.now().minus(window);

        List<TrafficEventEntity> events = trafficRepository
                .findByEnvironmentAndOccurredAtAfterOrderByOccurredAtDesc(env, since, PageRequest.of(0, 2000));

        long total = trafficRepository.countByEnvironmentAndOccurredAtAfter(env, since);
        long blocked = trafficRepository.countByEnvironmentAndDecisionAndOccurredAtAfter(
                env, TrafficEventEntity.Decision.BLOCKED, since);
        long allowed = Math.max(0L, total - blocked);
        long serverErrors = trafficRepository.countServerErrors(env, since);
        Double avgLatObj = trafficRepository.findAvgLatency(env, since);
        double avgLatency = avgLatObj == null ? 0.0 : Math.round(avgLatObj * 10.0) / 10.0;

        long[] latencies = events.stream().mapToLong(TrafficEventEntity::getLatencyMs).sorted().toArray();
        long p50 = percentile(latencies, 0.50);
        long p95 = percentile(latencies, 0.95);
        long p99 = percentile(latencies, 0.99);

        double windowSeconds = Math.max(1.0, window.toSeconds());
        // Report recent 60s RPS when traffic is active so demo bursts show realistic live RPS
        Instant lastMinute = Instant.now().minus(60, ChronoUnit.SECONDS);
        long recentMinuteCount = trafficRepository.countByEnvironmentAndOccurredAtAfter(env, lastMinute);
        double rps = recentMinuteCount > 0
                ? Math.round((recentMinuteCount / 60.0) * 10.0) / 10.0
                : Math.round((total / windowSeconds) * 100.0) / 100.0;

        double successRate = total == 0 ? 100.0 : Math.round(((double) (total - blocked - serverErrors) / total) * 10000.0) / 100.0;
        double errorRate = total == 0 ? 0.0 : Math.round(((double) serverErrors / total) * 10000.0) / 100.0;
        double blockedRate = total == 0 ? 0.0 : Math.round(((double) blocked / total) * 10000.0) / 100.0;

        long activeUsers = userRepository.countByAccountStatus(AppUser.AccountStatus.ACTIVE)
                + userRepository.countByAccountStatus(AppUser.AccountStatus.THROTTLED);
        long activeKeys = apiKeyRepository.countByStatus(ApiKey.KeyStatus.ACTIVE);
        long activeIncidents = incidentRepository.countByStatusNot(Incident.IncidentStatus.RESOLVED);

        List<ChartPointDto> series = buildSeries(env, since);
        List<EndpointShareDto> endpointDist = buildEndpointShares(env, since, total);
        List<TopConsumerDto> topConsumers = buildTopConsumers(env, since);

        long s2xx = 0;
        long s4xx = 0;
        long s5xx = 0;
        for (Object[] row : trafficRepository.countByStatusCode(env, since)) {
            int code = ((Number) row[0]).intValue();
            long cnt = ((Number) row[1]).longValue();
            if (code >= 200 && code < 300) s2xx += cnt;
            else if (code >= 400 && code < 500) s4xx += cnt;
            else if (code >= 500) s5xx += cnt;
        }

        return new OverviewMetricsDto(
                env, range, total, allowed, blocked, rps, avgLatency, p50, p95, p99,
                Math.max(0.0, successRate), errorRate, blockedRate,
                activeUsers, activeKeys, activeIncidents,
                series, endpointDist, topConsumers, s2xx, s4xx, s5xx
        );
    }

    @Transactional(readOnly = true)
    public AnalyticsReportDto getAnalyticsReport(String environment, String range) {
        String env = (environment == null || environment.isBlank()) ? "Production" : environment;
        String safeRange = (range == null || range.isBlank()) ? "Daily" : range;
        Duration duration = switch (safeRange.toLowerCase()) {
            case "weekly" -> Duration.ofDays(7);
            case "monthly" -> Duration.ofDays(30);
            default -> Duration.ofHours(24);
        };
        Instant since = Instant.now().minus(duration);
        List<AnalyticsBucket> buckets = bucketRepository
                .findByEnvironmentAndGranularityAndBucketStartAfterOrderByBucketStartAsc(env, "MINUTE", since);

        long total = 0;
        long blocked = 0;
        long totalLatency = 0;
        Map<String, Long> byPlan = new LinkedHashMap<>();
        byPlan.put("Enterprise", 0L);
        byPlan.put("Pro", 0L);
        byPlan.put("Free", 0L);

        Map<String, long[]> byLabel = new LinkedHashMap<>();
        for (AnalyticsBucket b : buckets) {
            total += b.getTotalRequests();
            blocked += b.getBlockedRequests();
            totalLatency += b.getTotalLatencyMs();
            String planName = switch (b.getPlanCode().toUpperCase()) {
                case "ENTERPRISE" -> "Enterprise";
                case "PRO" -> "Pro";
                default -> "Free";
            };
            byPlan.merge(planName, b.getTotalRequests(), Long::sum);

            String label = BUCKET_FMT.format(b.getBucketStart());
            long[] pair = byLabel.computeIfAbsent(label, k -> new long[2]);
            pair[0] += b.getTotalRequests();
            pair[1] += b.getBlockedRequests();
        }

        List<GrowthPointDto> bars = byLabel.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .skip(Math.max(0, byLabel.size() - 7L))
                .map(e -> new GrowthPointDto(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();

        long finalTotal = Math.max(1L, total);
        List<PlanUsageDto> planUsage = byPlan.entrySet().stream()
                .map(e -> new PlanUsageDto(
                        e.getKey() + " Tier",
                        e.getValue(),
                        (int) Math.round((e.getValue() * 100.0) / finalTotal)
                ))
                .toList();

        double blockedRatio = total == 0 ? 0.0 : Math.round((blocked * 10000.0) / total) / 100.0;
        long avgLat = total == 0 ? 0L : Math.round((double) totalLatency / total);
        double growthPercent = 0.0;
        if (bars.size() >= 2) {
            int mid = bars.size() / 2;
            long firstHalf = bars.subList(0, mid).stream().mapToLong(GrowthPointDto::totalRequests).sum();
            long secondHalf = bars.subList(mid, bars.size()).stream().mapToLong(GrowthPointDto::totalRequests).sum();
            if (firstHalf > 0) {
                growthPercent = Math.round(((double) (secondHalf - firstHalf) * 1000.0) / firstHalf) / 10.0;
            }
        }

        return new AnalyticsReportDto(safeRange, total, blocked, blockedRatio, avgLat, growthPercent, bars, planUsage);
    }

    private List<ChartPointDto> buildSeries(String env, Instant since) {
        List<AnalyticsBucket> buckets = bucketRepository
                .findByEnvironmentAndGranularityAndBucketStartAfterOrderByBucketStartAsc(env, "MINUTE", since);
        Map<String, long[]> grouped = new LinkedHashMap<>();
        for (AnalyticsBucket b : buckets) {
            String label = BUCKET_FMT.format(b.getBucketStart());
            long[] counts = grouped.computeIfAbsent(label, k -> new long[2]);
            counts[0] += b.getAllowedRequests();
            counts[1] += b.getBlockedRequests();
        }
        return grouped.entrySet().stream()
                .skip(Math.max(0, grouped.size() - 12L))
                .map(e -> {
                    long allow = e.getValue()[0];
                    long blk = e.getValue()[1];
                    return new ChartPointDto(
                            e.getKey(),
                            allow,
                            blk,
                            Math.round((allow / 60.0) * 100.0) / 100.0,
                            Math.round((blk / 60.0) * 100.0) / 100.0
                    );
                })
                .toList();
    }

    private List<EndpointShareDto> buildEndpointShares(String env, Instant since, long total) {
        long denom = Math.max(1L, total);
        return trafficRepository.summarizeByEndpoint(env, since).stream()
                .limit(6)
                .map(row -> {
                    String ep = (String) row[0];
                    long cnt = ((Number) row[1]).longValue();
                    long blk = ((Number) row[2]).longValue();
                    double lat = ((Number) row[3]).doubleValue();
                    return new EndpointShareDto(
                            ep,
                            cnt,
                            blk,
                            (int) Math.round((cnt * 100.0) / denom),
                            Math.round(lat * 10.0) / 10.0
                    );
                })
                .toList();
    }

    private List<TopConsumerDto> buildTopConsumers(String env, Instant since) {
        return trafficRepository.summarizeByUser(env, since).stream()
                .limit(5)
                .map(row -> {
                    String userCode = (String) row[0];
                    long cnt = ((Number) row[1]).longValue();
                    long blk = ((Number) row[2]).longValue();
                    String plan = userRepository.findByUserCode(userCode)
                            .map(u -> u.getPlan().getName())
                            .orElse("Unknown");
                    return new TopConsumerDto(userCode, plan, cnt, blk);
                })
                .toList();
    }

    private Duration parseDuration(String range) {
        return switch (range.toLowerCase()) {
            case "last 15m" -> Duration.ofMinutes(15);
            case "last 1h" -> Duration.ofHours(1);
            case "last 7d" -> Duration.ofDays(7);
            default -> Duration.ofHours(24);
        };
    }

    private long percentile(long[] sorted, double p) {
        if (sorted.length == 0) return 0L;
        int idx = Math.min(sorted.length - 1, Math.max(0, (int) Math.ceil(p * sorted.length) - 1));
        return sorted[idx];
    }
}
