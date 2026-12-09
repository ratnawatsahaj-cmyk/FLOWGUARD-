package io.flowguard.service;

import io.flowguard.config.FlowguardProperties;
import io.flowguard.domain.entity.*;
import io.flowguard.dto.IntelligenceIncidentDtos.*;
import io.flowguard.events.TrafficEventMessage;
import io.flowguard.exception.ResourceNotFoundException;
import io.flowguard.repository.*;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Statistical anomaly detection engine using rolling mean, sample standard deviation,
 * Z-score spike detection, blocked-request ratio thresholds, and latency bounds.
 * Clearly statistical (not a trained ML model).
 */
@Service
public class AnomalyDetectionService {

    private static final Logger log = LoggerFactory.getLogger(AnomalyDetectionService.class);
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss 'UTC'").withZone(ZoneOffset.UTC);

    private final AnomalyRecordRepository anomalyRepository;
    private final AiRecommendationRepository recommendationRepository;
    private final RateLimitPolicyRepository policyRepository;
    private final IncidentRepository incidentRepository;
    private final TrafficEventRepository trafficRepository;
    private final AuditLogService auditLogService;
    private final FlowguardProperties properties;

    // Sliding window of recent per-endpoint latency & event timestamps for lightweight statistical evaluation
    private final ConcurrentHashMap<String, Deque<Long>> endpointLatencies = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Instant> lastAutoIncidentByEndpoint = new ConcurrentHashMap<>();

    public AnomalyDetectionService(
            AnomalyRecordRepository anomalyRepository,
            AiRecommendationRepository recommendationRepository,
            RateLimitPolicyRepository policyRepository,
            IncidentRepository incidentRepository,
            TrafficEventRepository trafficRepository,
            AuditLogService auditLogService,
            FlowguardProperties properties) {
        this.anomalyRepository = anomalyRepository;
        this.recommendationRepository = recommendationRepository;
        this.policyRepository = policyRepository;
        this.incidentRepository = incidentRepository;
        this.trafficRepository = trafficRepository;
        this.auditLogService = auditLogService;
        this.properties = properties;
    }

    @Transactional
    public void evaluateAfterEvent(TrafficEventMessage event) {
        Deque<Long> window = endpointLatencies.computeIfAbsent(event.endpoint(), k -> new ArrayDeque<>());
        synchronized (window) {
            window.addLast(event.latencyMs());
            while (window.size() > 60) {
                window.pollFirst();
            }
        }

        // Evaluate statistical window over the last 5 minutes for this endpoint
        Instant since = Instant.now().minus(5, ChronoUnit.MINUTES);
        List<TrafficEventEntity> recent = trafficRepository
                .findByEnvironmentAndOccurredAtAfterOrderByOccurredAtDesc(
                        event.environment(), since, PageRequest.of(0, 200))
                .stream()
                .filter(t -> t.getEndpoint().equals(event.endpoint()))
                .toList();

        if (recent.size() < properties.getAnomaly().getMinSamples()) {
            return;
        }

        long blockedCount = recent.stream().filter(t -> t.getDecision() == TrafficEventEntity.Decision.BLOCKED).count();
        long errorCount = recent.stream().filter(t -> t.getHttpStatus() >= 500).count();
        double blockedRatio = (double) blockedCount / recent.size();
        double errorRatio = (double) errorCount / recent.size();

        double[] latStats = meanAndStdDev(recent.stream().mapToDouble(TrafficEventEntity::getLatencyMs).toArray());
        double meanLat = latStats[0];
        double stdLat = Math.max(1.0, latStats[1]);
        double zScore = (event.latencyMs() - meanLat) / stdLat;

        boolean latencySpike = event.latencyMs() > properties.getAnomaly().getLatencyThresholdMs()
                && zScore >= properties.getAnomaly().getZScoreThreshold();
        boolean highBlockRate = blockedRatio >= properties.getAnomaly().getBlockedRatioThreshold();
        boolean highErrorRate = errorRatio >= properties.getAnomaly().getErrorRatioThreshold();

        if (!latencySpike && !highBlockRate && !highErrorRate) {
            return;
        }

        Instant lastRaised = lastAutoIncidentByEndpoint.get(event.endpoint());
        if (lastRaised != null && lastRaised.isAfter(Instant.now().minus(2, ChronoUnit.MINUTES))) {
            return;
        }
        lastAutoIncidentByEndpoint.put(event.endpoint(), Instant.now());

        String type = latencySpike ? "Latency Spike (Z-Score)"
                : highBlockRate ? "Excessive Rate-Limit Violations"
                : "Elevated 5xx Error Rate";
        int riskScore = Math.min(99, (int) Math.round(
                55 + blockedRatio * 35 + errorRatio * 35 + Math.max(0, zScore) * 4));
        AnomalyRecord.AnomalySeverity severity = riskScore >= 85
                ? AnomalyRecord.AnomalySeverity.CRITICAL
                : riskScore >= 70 ? AnomalyRecord.AnomalySeverity.HIGH : AnomalyRecord.AnomalySeverity.MEDIUM;

        AnomalyRecord anomaly = new AnomalyRecord();
        anomaly.setAnomalyCode("anom-" + Long.toHexString(System.currentTimeMillis()));
        anomaly.setAnomalyType(type);
        anomaly.setSeverity(severity);
        anomaly.setAffectedEndpoint(event.endpoint());
        anomaly.setAffectedUserCode(event.userId());
        anomaly.setRiskScore(riskScore);
        anomaly.setObservedValue(highBlockRate ? blockedRatio * 100.0 : (double) event.latencyMs());
        anomaly.setBaselineMean(Math.round(meanLat * 10.0) / 10.0);
        anomaly.setBaselineStdDev(Math.round(stdLat * 10.0) / 10.0);
        anomaly.setZScore(Math.round(Math.max(zScore, blockedRatio * 10.0) * 100.0) / 100.0);
        anomaly.setFrequencyLabel(recent.size() + " req/5m (" + Math.round(blockedRatio * 100) + "% blocked)");
        anomaly.setEvidence(String.format(
                "Sample n=%d on %s: blocked=%.1f%%, 5xx=%.1f%%, meanLatency=%.1fms (std=%.1fms), latest=%dms",
                recent.size(), event.endpoint(), blockedRatio * 100, errorRatio * 100, meanLat, stdLat, event.latencyMs()));
        anomaly.setRecommendedAction(highBlockRate
                ? "Tighten burst cap or inspect " + event.userId()
                : "Scale upstream workers & enforce sliding window");
        anomaly.setEnvironment(event.environment());
        anomalyRepository.save(anomaly);

        if (severity == AnomalyRecord.AnomalySeverity.CRITICAL || severity == AnomalyRecord.AnomalySeverity.HIGH) {
            createIncidentFromAnomaly(anomaly, event.serviceId(), event.policyCode());
        }
    }

    private void createIncidentFromAnomaly(AnomalyRecord anomaly, String serviceSlug, String policyCode) {
        if (incidentRepository.findFirstByEndpointAndStatusNotOrderByDetectedAtDesc(
                anomaly.getAffectedEndpoint(), Incident.IncidentStatus.RESOLVED).isPresent()) {
            return;
        }

        Incident inc = new Incident();
        inc.setIncidentCode("INC-" + (4822 + incidentRepository.count()));
        inc.setTitle(anomaly.getAnomalyType() + " on " + anomaly.getAffectedEndpoint());
        inc.setShortTitle(anomaly.getAnomalyType() + " (" + anomaly.getAffectedEndpoint() + ")");
        inc.setSeverity(anomaly.getSeverity() == AnomalyRecord.AnomalySeverity.CRITICAL
                ? Incident.IncidentSeverity.CRITICAL
                : Incident.IncidentSeverity.HIGH);
        inc.setStatus(Incident.IncidentStatus.OPEN);
        inc.setStatusDetail("Active · Auto-Detected");
        inc.setServiceSlug(serviceSlug == null ? "api-gateway" : serviceSlug);
        inc.setAffectedServices((serviceSlug == null ? "api-gateway" : serviceSlug) + ", rate-limiter");
        inc.setEndpoint(anomaly.getAffectedEndpoint());
        inc.setDescription("Automatically opened from statistical anomaly " + anomaly.getAnomalyCode() + ": " + anomaly.getEvidence());
        inc.setAiSummary(anomaly.getEvidence() + " Recommended: " + anomaly.getRecommendedAction());
        inc.setRootCause("Traffic burst / violation ratio exceeded configured anomaly sensitivity thresholds.");
        inc.setRemediationSteps("1. Review " + anomaly.getAffectedUserCode() + " quota||2. Tighten policy "
                + (policyCode != null ? policyCode : "on " + anomaly.getAffectedEndpoint()));
        inc.setTargetPolicyCode(policyCode != null ? policyCode : "pol-1");
        inc.setAnomalyId(anomaly.getId());
        inc.setEnvironment(anomaly.getEnvironment());

        IncidentTimelineEntry entry = new IncidentTimelineEntry();
        entry.setIncident(inc);
        entry.setTone(IncidentTimelineEntry.Tone.DANGER);
        entry.setMessage("Anomaly engine opened incident: " + anomaly.getEvidence());
        inc.getTimeline().add(entry);

        incidentRepository.save(inc);
        log.info("Auto-created incident {} from anomaly {}", inc.getIncidentCode(), anomaly.getAnomalyCode());
    }

    public static double[] meanAndStdDev(double[] values) {
        if (values == null || values.length == 0) {
            return new double[]{0.0, 0.0};
        }
        double sum = 0.0;
        for (double v : values) sum += v;
        double mean = sum / values.length;
        if (values.length < 2) {
            return new double[]{mean, 0.0};
        }
        double sq = 0.0;
        for (double v : values) {
            double d = v - mean;
            sq += d * d;
        }
        return new double[]{mean, Math.sqrt(sq / (values.length - 1))};
    }

    @Transactional(readOnly = true)
    public List<AnomalyDto> listAnomalies() {
        return anomalyRepository.findTop50ByOrderByDetectedAtDesc().stream()
                .map(a -> new AnomalyDto(
                        a.getAnomalyCode(),
                        a.getAnomalyType(),
                        a.getSeverity().name(),
                        a.getAffectedEndpoint(),
                        a.getAffectedUserCode(),
                        a.getRiskScore(),
                        a.getObservedValue(),
                        a.getBaselineMean(),
                        a.getBaselineStdDev(),
                        a.getZScore(),
                        a.getEvidence(),
                        a.getRecommendedAction(),
                        TS_FMT.format(a.getDetectedAt())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<RiskConsumerDto> listRiskConsumers() {
        Map<String, AnomalyRecord> latestByUser = new LinkedHashMap<>();
        for (AnomalyRecord rec : anomalyRepository.findTop50ByOrderByDetectedAtDesc()) {
            latestByUser.putIfAbsent(rec.getAffectedUserCode(), rec);
        }
        return latestByUser.values().stream()
                .map(rec -> new RiskConsumerDto(
                        rec.getAffectedUserCode(),
                        rec.getRiskScore(),
                        rec.getAnomalyType(),
                        rec.getFrequencyLabel(),
                        rec.getRecommendedAction(),
                        rec.getSeverity() == AnomalyRecord.AnomalySeverity.CRITICAL ? "danger"
                                : rec.getSeverity() == AnomalyRecord.AnomalySeverity.HIGH ? "warning" : "success"
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AiRecommendationDto> listRecommendations() {
        return recommendationRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toRecDto)
                .toList();
    }

    @Transactional
    public AiRecommendationDto approveRecommendation(String recCode, String actorEmail, String clientIp) {
        AiRecommendation rec = recommendationRepository.findByRecCode(recCode)
                .orElseThrow(() -> new ResourceNotFoundException("Recommendation not found: " + recCode));
        rec.setStatus(AiRecommendation.RecommendationStatus.APPROVED);
        rec.setReviewedBy(actorEmail);
        rec.setReviewedAt(Instant.now());
        recommendationRepository.save(rec);

        policyRepository.findByPolicyCode(rec.getTargetPolicyCode()).ifPresent(pol -> {
            pol.setMaxRequests(rec.getSuggestedMaxRequests());
            pol.setBurstCapacity(rec.getSuggestedBurst());
            pol.setStatus(RateLimitPolicy.PolicyStatus.ACTIVE);
            policyRepository.save(pol);
        });

        auditLogService.record(actorEmail, "ai.recommendation.approved", AuditLog.AuditCategory.AI,
                rec.getRecCode().toUpperCase() + " (" + rec.getTitle() + ")",
                clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toRecDto(rec);
    }

    @Transactional
    public AiRecommendationDto rejectRecommendation(String recCode, String actorEmail, String clientIp) {
        AiRecommendation rec = recommendationRepository.findByRecCode(recCode)
                .orElseThrow(() -> new ResourceNotFoundException("Recommendation not found: " + recCode));
        rec.setStatus(AiRecommendation.RecommendationStatus.REJECTED);
        rec.setReviewedBy(actorEmail);
        rec.setReviewedAt(Instant.now());
        recommendationRepository.save(rec);

        auditLogService.record(actorEmail, "ai.recommendation.rejected", AuditLog.AuditCategory.AI,
                rec.getRecCode().toUpperCase() + " (" + rec.getTitle() + ")",
                clientIp, AuditLog.AuditStatus.SUCCESS, null);
        return toRecDto(rec);
    }

    private AiRecommendationDto toRecDto(AiRecommendation r) {
        String statusLabel = switch (r.getStatus()) {
            case PENDING_APPROVAL -> "Pending Approval";
            case APPROVED -> "Approved";
            case REJECTED -> "Rejected";
        };
        return new AiRecommendationDto(
                r.getRecCode(),
                r.getTitle(),
                r.getConfidence(),
                r.getExpectedImpact(),
                r.getProblem(),
                r.getSuggestedConfig(),
                r.getTargetPolicyCode(),
                r.getSuggestedMaxRequests(),
                r.getSuggestedBurst(),
                statusLabel
        );
    }
}
