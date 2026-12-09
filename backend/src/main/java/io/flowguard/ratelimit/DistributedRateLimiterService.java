package io.flowguard.ratelimit;

import io.flowguard.config.FlowguardProperties;
import io.flowguard.domain.entity.RateLimitPolicy;
import io.flowguard.repository.RateLimitPolicyRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

@Service
public class DistributedRateLimiterService {

    private static final Logger log = LoggerFactory.getLogger(DistributedRateLimiterService.class);

    private final RateLimitPolicyRepository policyRepository;
    private final RedisRateLimiterEngine redisEngine;
    private final DegradedLocalRateLimiter localFallback;
    private final FlowguardProperties properties;
    private final Counter allowedCounter;
    private final Counter blockedCounter;
    private final Counter redisErrorCounter;
    private final AtomicBoolean lastRedisHealthy = new AtomicBoolean(false);

    public DistributedRateLimiterService(
            RateLimitPolicyRepository policyRepository,
            RedisRateLimiterEngine redisEngine,
            DegradedLocalRateLimiter localFallback,
            FlowguardProperties properties,
            MeterRegistry meterRegistry) {
        this.policyRepository = policyRepository;
        this.redisEngine = redisEngine;
        this.localFallback = localFallback;
        this.properties = properties;
        this.allowedCounter = Counter.builder("flowguard.ratelimit.decisions")
                .tag("decision", "allowed")
                .register(meterRegistry);
        this.blockedCounter = Counter.builder("flowguard.ratelimit.decisions")
                .tag("decision", "blocked")
                .register(meterRegistry);
        this.redisErrorCounter = Counter.builder("flowguard.ratelimit.redis.errors")
                .register(meterRegistry);
    }

    public RateLimitDecision checkRequest(
            String environment,
            String endpoint,
            String userCode,
            String apiKeyPrefix,
            String clientIp,
            String planCode,
            String requestId) {

        List<RateLimitPolicy> candidates = policyRepository.findByEnvironmentOrderByIdAsc(environment).stream()
                .filter(p -> p.getStatus() != RateLimitPolicy.PolicyStatus.PAUSED)
                .filter(p -> matchesPolicy(p, endpoint, clientIp, planCode))
                .sorted(Comparator.comparingInt(this::specificityScore).reversed())
                .toList();

        if (candidates.isEmpty()) {
            allowedCounter.increment();
            return RateLimitDecision.allowUnthrottled(lastRedisHealthy.get() ? "redis-distributed" : "no-matching-policy");
        }

        RateLimitPolicy policy = candidates.get(0);
        String identity = resolveIdentity(policy, userCode, apiKeyPrefix, clientIp, planCode, endpoint);

        RateLimitDecision decision;
        try {
            decision = redisEngine.evaluate(policy, identity, requestId);
            lastRedisHealthy.set(true);
        } catch (DataAccessException | IllegalStateException ex) {
            lastRedisHealthy.set(false);
            redisErrorCounter.increment();
            log.warn("Redis rate-limiter unavailable ({}); applying failure mode {}",
                    ex.getClass().getSimpleName(), properties.getRateLimit().getRedisFailureMode());
            decision = handleRedisFailure(policy, identity, requestId);
        }

        if (decision.allowed()) {
            allowedCounter.increment();
        } else {
            blockedCounter.increment();
        }
        return decision;
    }

    public boolean isRedisHealthy() {
        return lastRedisHealthy.get();
    }

    private RateLimitDecision handleRedisFailure(RateLimitPolicy policy, String identity, String requestId) {
        return switch (properties.getRateLimit().getRedisFailureMode()) {
            case FAIL_OPEN -> new RateLimitDecision(
                    true, false, policy.getMaxRequests(), policy.getMaxRequests(),
                    policy.getWindowSeconds(), 0, policy.getAlgorithm().name(),
                    policy.getPolicyCode(), policy.getName(), "redis-unavailable-fail-open"
            );
            case FAIL_CLOSED -> new RateLimitDecision(
                    false, false, policy.getMaxRequests(), 0,
                    policy.getWindowSeconds(), policy.getWindowSeconds(), policy.getAlgorithm().name(),
                    policy.getPolicyCode(), policy.getName(), "redis-unavailable-fail-closed"
            );
            case DEGRADED_LOCAL -> localFallback.evaluate(policy, identity, requestId);
        };
    }

    private boolean matchesPolicy(RateLimitPolicy policy, String endpoint, String clientIp, String planCode) {
        String pattern = policy.getEndpointPattern();
        boolean endpointMatches = "All Endpoints".equalsIgnoreCase(pattern)
                || "*".equals(pattern)
                || endpoint.equals(pattern)
                || endpoint.startsWith(pattern);
        if (!endpointMatches) {
            return false;
        }

        String planScope = policy.getPlanScope() == null ? "All Plans" : policy.getPlanScope();
        if ("Free Only".equalsIgnoreCase(planScope) && !"FREE".equalsIgnoreCase(planCode)) {
            return false;
        }
        if ("Pro & Free".equalsIgnoreCase(planScope)
                && !"PRO".equalsIgnoreCase(planCode)
                && !"FREE".equalsIgnoreCase(planCode)) {
            return false;
        }
        if ("Enterprise".equalsIgnoreCase(planScope) && !"ENTERPRISE".equalsIgnoreCase(planCode)) {
            return false;
        }

        String cidr = policy.getIpCidr();
        if (cidr != null && !cidr.isBlank() && !cidr.startsWith("0.0.0.0/0")) {
            String prefix = cidr.split("/")[0];
            String subnetPrefix = prefix.contains(".") ? prefix.substring(0, prefix.lastIndexOf('.')) : prefix;
            if (!clientIp.startsWith(subnetPrefix) && !"127.0.0.1".equals(clientIp) && !"0:0:0:0:0:0:0:1".equals(clientIp)) {
                return false;
            }
        }
        return true;
    }

    private int specificityScore(RateLimitPolicy policy) {
        int score = 0;
        if (!"All Endpoints".equalsIgnoreCase(policy.getEndpointPattern()) && !"*".equals(policy.getEndpointPattern())) {
            score += 10;
        }
        if (policy.getScopeType() == RateLimitPolicy.ScopeType.USER || policy.getScopeType() == RateLimitPolicy.ScopeType.IP) {
            score += 5;
        }
        if (!"All Plans".equalsIgnoreCase(policy.getPlanScope())) {
            score += 3;
        }
        return score;
    }

    private String resolveIdentity(
            RateLimitPolicy policy,
            String userCode,
            String apiKeyPrefix,
            String clientIp,
            String planCode,
            String endpoint) {
        return switch (policy.getScopeType()) {
            case IP -> clientIp;
            case USER -> userCode + ":" + apiKeyPrefix;
            case PLAN -> planCode + ":" + userCode;
            case ENDPOINT -> endpoint + ":" + userCode + ":" + apiKeyPrefix;
        };
    }
}
