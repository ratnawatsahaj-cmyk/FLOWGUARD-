package io.flowguard.ratelimit;

import io.flowguard.domain.entity.RateLimitPolicy;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

/**
 * Primary distributed rate limiter backed by Redis atomic Lua scripts.
 * Ensures multiple backend instances share exact rate-limit state without race conditions.
 */
@Component
public class RedisRateLimiterEngine implements RateLimiterStrategy {

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<List> tokenBucketScript;
    private final DefaultRedisScript<List> slidingWindowScript;
    private final DefaultRedisScript<List> fixedWindowScript;
    private final DefaultRedisScript<List> leakyBucketScript;

    public RedisRateLimiterEngine(
            StringRedisTemplate redisTemplate,
            @Qualifier("tokenBucketScript") DefaultRedisScript<List> tokenBucketScript,
            @Qualifier("slidingWindowScript") DefaultRedisScript<List> slidingWindowScript,
            @Qualifier("fixedWindowScript") DefaultRedisScript<List> fixedWindowScript,
            @Qualifier("leakyBucketScript") DefaultRedisScript<List> leakyBucketScript) {
        this.redisTemplate = redisTemplate;
        this.tokenBucketScript = tokenBucketScript;
        this.slidingWindowScript = slidingWindowScript;
        this.fixedWindowScript = fixedWindowScript;
        this.leakyBucketScript = leakyBucketScript;
    }

    @Override
    public RateLimitDecision evaluate(RateLimitPolicy policy, String identityKey, String requestId) {
        long nowMs = System.currentTimeMillis();
        int windowSec = Math.max(1, policy.getWindowSeconds());
        long windowMs = windowSec * 1000L;
        int maxReq = Math.max(1, policy.getMaxRequests());
        int burst = Math.max(0, policy.getBurstCapacity());

        List<?> raw;
        int effectiveLimit = maxReq;

        switch (policy.getAlgorithm()) {
            case TOKEN_BUCKET -> {
                int capacity = maxReq + burst;
                effectiveLimit = capacity;
                double refillPerMs = (double) maxReq / (double) windowMs;
                String redisKey = "fg:rl:tb:" + policy.getPolicyCode() + ":" + identityKey;
                raw = redisTemplate.execute(
                        tokenBucketScript,
                        List.of(redisKey),
                        String.valueOf(capacity),
                        String.valueOf(refillPerMs),
                        String.valueOf(nowMs),
                        String.valueOf(windowMs * 2)
                );
            }
            case SLIDING_WINDOW -> {
                String redisKey = "fg:rl:sw:" + policy.getPolicyCode() + ":" + identityKey;
                String member = nowMs + "-" + requestId;
                raw = redisTemplate.execute(
                        slidingWindowScript,
                        List.of(redisKey),
                        String.valueOf(maxReq),
                        String.valueOf(windowMs),
                        String.valueOf(nowMs),
                        member
                );
            }
            case FIXED_WINDOW -> {
                long epochSec = nowMs / 1000L;
                long bucket = epochSec / windowSec;
                long remainingSec = windowSec - (epochSec % windowSec);
                String redisKey = "fg:rl:fw:" + policy.getPolicyCode() + ":" + identityKey + ":" + bucket;
                raw = redisTemplate.execute(
                        fixedWindowScript,
                        List.of(redisKey),
                        String.valueOf(maxReq),
                        String.valueOf(windowSec),
                        String.valueOf(remainingSec)
                );
            }
            case LEAKY_BUCKET -> {
                int capacity = maxReq + burst;
                effectiveLimit = capacity;
                double leakPerMs = (double) maxReq / (double) windowMs;
                String redisKey = "fg:rl:lb:" + policy.getPolicyCode() + ":" + identityKey;
                raw = redisTemplate.execute(
                        leakyBucketScript,
                        List.of(redisKey),
                        String.valueOf(capacity),
                        String.valueOf(leakPerMs),
                        String.valueOf(nowMs),
                        String.valueOf(windowMs * 2)
                );
            }
            default -> throw new IllegalStateException("Unsupported algorithm: " + policy.getAlgorithm());
        }

        if (raw == null || raw.size() < 4) {
            throw new IllegalStateException("Unexpected Redis Lua response for policy " + policy.getPolicyCode());
        }

        boolean allowed = toLong(raw.get(0)) == 1L;
        int remaining = (int) toLong(raw.get(1));
        int resetSec = (int) toLong(raw.get(2));
        int retryAfterSec = (int) toLong(raw.get(3));

        return RateLimitDecision.fromPolicy(
                policy, allowed, effectiveLimit, remaining, resetSec, retryAfterSec, "redis-distributed"
        );
    }

    private long toLong(Object val) {
        if (val instanceof Number num) {
            return num.longValue();
        }
        return Long.parseLong(String.valueOf(val));
    }
}
