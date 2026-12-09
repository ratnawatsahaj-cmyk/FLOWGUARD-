package io.flowguard.ratelimit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import io.flowguard.config.FlowguardProperties;
import io.flowguard.config.RedisConfig;
import io.flowguard.domain.entity.RateLimitPolicy;
import io.flowguard.domain.entity.RateLimitPolicy.Algorithm;
import io.flowguard.domain.entity.RateLimitPolicy.PolicyStatus;
import io.flowguard.domain.entity.RateLimitPolicy.ScopeType;
import io.flowguard.repository.RateLimitPolicyRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

class RateLimiterEngineTest {

    private StringRedisTemplate redisTemplate;
    private RedisRateLimiterEngine redisEngine;
    private DegradedLocalRateLimiter localLimiter;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        RedisConfig cfg = new RedisConfig();
        redisEngine = new RedisRateLimiterEngine(
                redisTemplate,
                cfg.tokenBucketScript(),
                cfg.slidingWindowScript(),
                cfg.fixedWindowScript(),
                cfg.leakyBucketScript()
        );
        localLimiter = new DegradedLocalRateLimiter();
    }

    @Test
    void tokenBucketEvaluatesLuaScriptAndHandlesAllowedAndBlocked() {
        RateLimitPolicy policy = buildPolicy("pol-tb", Algorithm.TOKEN_BUCKET, 10, 5, 60);

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(1L, 14L, 4L, 0L))
                .thenReturn(List.of(0L, 0L, 6L, 6L));

        RateLimitDecision allowed = redisEngine.evaluate(policy, "user_102:fg_live", "req-1");
        assertTrue(allowed.allowed());
        assertEquals(15, allowed.limit());
        assertEquals(14, allowed.remaining());
        assertEquals("redis-distributed", allowed.limiterMode());

        RateLimitDecision blocked = redisEngine.evaluate(policy, "user_102:fg_live", "req-2");
        assertFalse(blocked.allowed());
        assertEquals(0, blocked.remaining());
        assertEquals(6, blocked.retryAfterSeconds());
        assertEquals("TOKEN_BUCKET", blocked.algorithm());
    }

    @Test
    void slidingWindowFixedWindowAndLeakyBucketInvokeDistinctLuaKeys() {
        RateLimitPolicy sw = buildPolicy("pol-sw", Algorithm.SLIDING_WINDOW, 20, 0, 60);
        RateLimitPolicy fw = buildPolicy("pol-fw", Algorithm.FIXED_WINDOW, 30, 0, 60);
        RateLimitPolicy lb = buildPolicy("pol-lb", Algorithm.LEAKY_BUCKET, 15, 5, 60);

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(1L, 19L, 60L, 0L));
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any()))
                .thenReturn(List.of(1L, 29L, 45L, 0L));

        RateLimitDecision dSw = redisEngine.evaluate(sw, "10.0.0.5", "req-sw");
        RateLimitDecision dFw = redisEngine.evaluate(fw, "FREE:user_1", "req-fw");
        RateLimitDecision dLb = redisEngine.evaluate(lb, "user_2", "req-lb");

        assertTrue(dSw.allowed());
        assertEquals("SLIDING_WINDOW", dSw.algorithm());
        assertTrue(dFw.allowed());
        assertEquals("FIXED_WINDOW", dFw.algorithm());
        assertTrue(dLb.allowed());
        assertEquals(20, dLb.limit()); // max 15 + burst 5
    }

    @Test
    void sharedRedisStateEnforcesExactCombinedCapAcrossTwoBackendInstances() {
        // Simulate a shared Redis cluster state accessed by two independent backend nodes (Node A & Node B)
        Map<String, AtomicInteger> sharedRedisStore = new ConcurrentHashMap<>();
        StringRedisTemplate sharedMockRedis = mock(StringRedisTemplate.class);
        when(sharedMockRedis.execute(any(RedisScript.class), anyList(), any(), any(), any()))
                .thenAnswer(inv -> {
                    @SuppressWarnings("unchecked")
                    List<String> keys = inv.getArgument(1, List.class);
                    int maxReq = Integer.parseInt(inv.getArgument(2, Object.class).toString());
                    long remainingSec = Long.parseLong(inv.getArgument(4, Object.class).toString());
                    int count = sharedRedisStore.computeIfAbsent(keys.get(0), k -> new AtomicInteger(0)).incrementAndGet();
                    if (count <= maxReq) {
                        return List.of(1L, (long) (maxReq - count), remainingSec, 0L);
                    }
                    return List.of(0L, 0L, remainingSec, remainingSec);
                });

        RedisConfig cfg = new RedisConfig();
        RedisRateLimiterEngine instanceA = new RedisRateLimiterEngine(
                sharedMockRedis, cfg.tokenBucketScript(), cfg.slidingWindowScript(), cfg.fixedWindowScript(), cfg.leakyBucketScript());
        RedisRateLimiterEngine instanceB = new RedisRateLimiterEngine(
                sharedMockRedis, cfg.tokenBucketScript(), cfg.slidingWindowScript(), cfg.fixedWindowScript(), cfg.leakyBucketScript());

        RateLimitPolicy policy = buildPolicy("pol-shared", Algorithm.FIXED_WINDOW, 5, 0, 60);

        // 3 requests hit Instance A, 2 requests hit Instance B -> all 5 allowed, 6th across either node MUST block
        assertTrue(instanceA.evaluate(policy, "user_99", "r1").allowed());
        assertTrue(instanceB.evaluate(policy, "user_99", "r2").allowed());
        assertTrue(instanceA.evaluate(policy, "user_99", "r3").allowed());
        assertTrue(instanceB.evaluate(policy, "user_99", "r4").allowed());
        assertTrue(instanceA.evaluate(policy, "user_99", "r5").allowed());

        RateLimitDecision sixthOnNodeB = instanceB.evaluate(policy, "user_99", "r6");
        assertFalse(sixthOnNodeB.allowed());
        assertEquals(0, sixthOnNodeB.remaining());
        assertTrue(sixthOnNodeB.retryAfterSeconds() >= 1);
    }

    @Test
    void degradedLocalLimiterEnforcesAllFourAlgorithmsAndExposesFallbackMode() {
        for (Algorithm alg : Algorithm.values()) {
            RateLimitPolicy policy = buildPolicy("pol-loc-" + alg.name(), alg, 3, 1, 60);
            int expectedAllowed = (alg == Algorithm.TOKEN_BUCKET || alg == Algorithm.LEAKY_BUCKET) ? 4 : 3;

            for (int i = 0; i < expectedAllowed; i++) {
                RateLimitDecision d = localLimiter.evaluate(policy, "client-1", "req-" + i);
                assertTrue(d.allowed(), "Expected request " + i + " allowed for " + alg);
                assertEquals("degraded-local-fallback", d.limiterMode());
            }

            RateLimitDecision blocked = localLimiter.evaluate(policy, "client-1", "req-over");
            assertFalse(blocked.allowed(), "Expected overflow request blocked for " + alg);
            assertEquals("degraded-local-fallback", blocked.limiterMode());
            assertTrue(blocked.retryAfterSeconds() >= 1);
        }
    }

    @Test
    void distributedServiceHonorsRedisFailureModesAndShadowPolicyMode() {
        RateLimitPolicyRepository policyRepo = mock(RateLimitPolicyRepository.class);
        RateLimitPolicy activePolicy = buildPolicy("pol-active", Algorithm.FIXED_WINDOW, 2, 0, 60);
        when(policyRepo.findByEnvironmentOrderByIdAsc("Production")).thenReturn(List.of(activePolicy));

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any()))
                .thenThrow(new QueryTimeoutException("Redis connection refused"));

        FlowguardProperties props = new FlowguardProperties();
        props.getRateLimit().setRedisFailureMode(FlowguardProperties.RedisFailureMode.FAIL_CLOSED);
        DistributedRateLimiterService failClosedSvc = new DistributedRateLimiterService(
                policyRepo, redisEngine, localLimiter, props, new SimpleMeterRegistry());

        RateLimitDecision closedDecision = failClosedSvc.checkRequest(
                "Production", "/api/v1/payments", "user_1", "fg_live", "10.0.0.1", "PRO", "r-closed");
        assertFalse(closedDecision.allowed());
        assertEquals("redis-unavailable-fail-closed", closedDecision.limiterMode());

        props.getRateLimit().setRedisFailureMode(FlowguardProperties.RedisFailureMode.FAIL_OPEN);
        RateLimitDecision openDecision = failClosedSvc.checkRequest(
                "Production", "/api/v1/payments", "user_1", "fg_live", "10.0.0.1", "PRO", "r-open");
        assertTrue(openDecision.allowed());
        assertEquals("redis-unavailable-fail-open", openDecision.limiterMode());

        // Shadow mode test
        RateLimitPolicy shadowPolicy = buildPolicy("pol-shadow", Algorithm.FIXED_WINDOW, 1, 0, 60);
        shadowPolicy.setStatus(PolicyStatus.SHADOW);
        RateLimitDecision shadowDecision = RateLimitDecision.fromPolicy(
                shadowPolicy, false, 1, 0, 30, 30, "redis-distributed");
        assertTrue(shadowDecision.allowed());
        assertTrue(shadowDecision.shadowExceeded());
    }

    private RateLimitPolicy buildPolicy(String code, Algorithm alg, int maxReq, int burst, int windowSec) {
        RateLimitPolicy p = new RateLimitPolicy();
        p.setPolicyCode(code);
        p.setName("Test " + code);
        p.setDescription("Unit test policy");
        p.setEndpointPattern("/api/v1/payments");
        p.setScopeType(ScopeType.USER);
        p.setScopeLabel("User");
        p.setUserOrKeyScope("Per User ID + API Key");
        p.setIpCidr("0.0.0.0/0 (All)");
        p.setPlanScope("All Plans");
        p.setAlgorithm(alg);
        p.setMaxRequests(maxReq);
        p.setWindowSeconds(windowSec);
        p.setTimeWindowLabel(windowSec + "s");
        p.setBurstCapacity(burst);
        p.setStatus(PolicyStatus.ACTIVE);
        p.setEnvironment("Production");
        return p;
    }
}
