package io.flowguard.events;

import io.flowguard.domain.entity.AnalyticsBucket;
import io.flowguard.domain.entity.TrafficEventEntity;
import io.flowguard.repository.AnalyticsBucketRepository;
import io.flowguard.repository.ApiKeyRepository;
import io.flowguard.repository.AppUserRepository;
import io.flowguard.repository.RateLimitPolicyRepository;
import io.flowguard.repository.TrafficEventRepository;
import io.flowguard.service.AnomalyDetectionService;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TrafficEventProcessor {

    private static final Logger log = LoggerFactory.getLogger(TrafficEventProcessor.class);

    private final TrafficEventRepository trafficRepository;
    private final AnalyticsBucketRepository bucketRepository;
    private final AppUserRepository userRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final RateLimitPolicyRepository policyRepository;
    private final AnomalyDetectionService anomalyDetectionService;

    public TrafficEventProcessor(
            TrafficEventRepository trafficRepository,
            AnalyticsBucketRepository bucketRepository,
            AppUserRepository userRepository,
            ApiKeyRepository apiKeyRepository,
            RateLimitPolicyRepository policyRepository,
            AnomalyDetectionService anomalyDetectionService) {
        this.trafficRepository = trafficRepository;
        this.bucketRepository = bucketRepository;
        this.userRepository = userRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.policyRepository = policyRepository;
        this.anomalyDetectionService = anomalyDetectionService;
    }

    @Transactional
    public synchronized void processEvent(TrafficEventMessage msg) {
        if (trafficRepository.existsByRequestId(msg.requestId())) {
            log.debug("Skipping duplicate traffic event requestId={}", msg.requestId());
            return;
        }

        TrafficEventEntity entity = new TrafficEventEntity();
        entity.setRequestId(msg.requestId());
        entity.setCorrelationId(msg.correlationId());
        entity.setUserCode(msg.userId());
        entity.setApiKeyPrefix(msg.apiKeyPrefix());
        entity.setHttpMethod(msg.httpMethod());
        entity.setEndpoint(msg.endpoint());
        entity.setHttpStatus(msg.httpStatus());
        entity.setStatusText(msg.statusText());
        entity.setLatencyMs(msg.latencyMs());
        entity.setDecision(TrafficEventEntity.Decision.valueOf(msg.decision()));
        entity.setAlgorithm(msg.algorithm());
        entity.setPolicyCode(msg.policyCode());
        entity.setServiceSlug(msg.serviceId());
        entity.setClientIp(msg.clientIp());
        entity.setRegion(msg.region());
        entity.setEnvironment(msg.environment());
        entity.setSimulated(msg.simulated());
        entity.setOccurredAt(msg.timestamp());
        trafficRepository.save(entity);

        updateAnalyticsBucket(msg);
        updateCounters(msg);
        anomalyDetectionService.evaluateAfterEvent(msg);
    }

    private void updateAnalyticsBucket(TrafficEventMessage msg) {
        Instant minuteBucket = msg.timestamp().truncatedTo(ChronoUnit.MINUTES);
        String planCode = msg.planCode() == null || msg.planCode().isBlank() ? "FREE" : msg.planCode();
        AnalyticsBucket bucket = bucketRepository
                .findByBucketStartAndGranularityAndEnvironmentAndEndpointAndPlanCode(
                        minuteBucket, "MINUTE", msg.environment(), msg.endpoint(), planCode)
                .orElseGet(() -> {
                    AnalyticsBucket created = new AnalyticsBucket();
                    created.setBucketStart(minuteBucket);
                    created.setGranularity("MINUTE");
                    created.setEnvironment(msg.environment());
                    created.setEndpoint(msg.endpoint());
                    created.setPlanCode(planCode);
                    return created;
                });

        bucket.setTotalRequests(bucket.getTotalRequests() + 1);
        if ("BLOCKED".equals(msg.decision())) {
            bucket.setBlockedRequests(bucket.getBlockedRequests() + 1);
        } else {
            bucket.setAllowedRequests(bucket.getAllowedRequests() + 1);
        }
        if (msg.httpStatus() >= 500) {
            bucket.setErrorRequests(bucket.getErrorRequests() + 1);
        }
        bucket.setTotalLatencyMs(bucket.getTotalLatencyMs() + msg.latencyMs());
        if (msg.latencyMs() > bucket.getMaxLatencyMs()) {
            bucket.setMaxLatencyMs(msg.latencyMs());
        }
        bucketRepository.save(bucket);
    }

    private void updateCounters(TrafficEventMessage msg) {
        userRepository.findByUserCode(msg.userId()).ifPresent(user -> {
            user.setUsage24h(user.getUsage24h() + 1);
            userRepository.save(user);
        });

        if (msg.policyCode() != null && !"none".equals(msg.policyCode())) {
            policyRepository.findByPolicyCode(msg.policyCode()).ifPresent(pol -> {
                if ("BLOCKED".equals(msg.decision())) {
                    pol.setBlocked24h(pol.getBlocked24h() + 1);
                }
                int estUtil = (int) Math.min(100, Math.max(5, Math.round((pol.getBlocked24h() % 100) * 0.8 + 20)));
                pol.setUtilizationPercent(estUtil);
                policyRepository.save(pol);
            });
        }

        if (msg.apiKeyPrefix() != null && msg.apiKeyPrefix().startsWith("fg_live_")) {
            apiKeyRepository.findAll().stream()
                    .filter(k -> msg.apiKeyPrefix().equals(k.getKeyPrefix()))
                    .findFirst()
                    .ifPresent(k -> {
                        k.setUsage24h(k.getUsage24h() + 1);
                        k.setLastUsedAt(msg.timestamp());
                        apiKeyRepository.save(k);
                    });
        }
    }
}
