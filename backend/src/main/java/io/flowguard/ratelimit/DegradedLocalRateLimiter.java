package io.flowguard.ratelimit;

import io.flowguard.domain.entity.RateLimitPolicy;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Single-node degraded fallback rate limiter used ONLY when Redis is unavailable
 * and flowguard.rate-limit.redis-failure-mode=DEGRADED_LOCAL.
 * Responses explicitly expose X-Flowguard-Limiter-Mode: degraded-local-fallback.
 */
@Component
public class DegradedLocalRateLimiter implements RateLimiterStrategy {

    private static final String MODE = "degraded-local-fallback";

    private static final class TokenState {
        double tokens;
        long lastRefillMs;
        TokenState(double tokens, long lastRefillMs) {
            this.tokens = tokens;
            this.lastRefillMs = lastRefillMs;
        }
    }

    private static final class FixedState {
        long bucket;
        int count;
        FixedState(long bucket, int count) {
            this.bucket = bucket;
            this.count = count;
        }
    }

    private static final class LeakyState {
        double water;
        long lastLeakMs;
        LeakyState(double water, long lastLeakMs) {
            this.water = water;
            this.lastLeakMs = lastLeakMs;
        }
    }

    private final ConcurrentHashMap<String, TokenState> tokenBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Deque<Long>> slidingLogs = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, FixedState> fixedCounters = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LeakyState> leakyBuckets = new ConcurrentHashMap<>();

    @Override
    public RateLimitDecision evaluate(RateLimitPolicy policy, String identityKey, String requestId) {
        long nowMs = System.currentTimeMillis();
        int windowSec = Math.max(1, policy.getWindowSeconds());
        long windowMs = windowSec * 1000L;
        int maxReq = Math.max(1, policy.getMaxRequests());
        int burst = Math.max(0, policy.getBurstCapacity());
        String key = policy.getPolicyCode() + ":" + identityKey;

        return switch (policy.getAlgorithm()) {
            case TOKEN_BUCKET -> evalTokenBucket(policy, key, maxReq, burst, windowMs, nowMs);
            case SLIDING_WINDOW -> evalSlidingWindow(policy, key, maxReq, windowMs, nowMs);
            case FIXED_WINDOW -> evalFixedWindow(policy, key, maxReq, windowSec, nowMs);
            case LEAKY_BUCKET -> evalLeakyBucket(policy, key, maxReq, burst, windowMs, nowMs);
        };
    }

    private RateLimitDecision evalTokenBucket(
            RateLimitPolicy policy, String key, int maxReq, int burst, long windowMs, long nowMs) {
        int capacity = maxReq + burst;
        double refillPerMs = (double) maxReq / (double) windowMs;
        TokenState state = tokenBuckets.computeIfAbsent(key, k -> new TokenState(capacity, nowMs));
        synchronized (state) {
            long elapsed = Math.max(0L, nowMs - state.lastRefillMs);
            state.tokens = Math.min(capacity, state.tokens + elapsed * refillPerMs);
            state.lastRefillMs = nowMs;

            boolean allowed = state.tokens >= 1.0;
            int retryAfter = 0;
            if (allowed) {
                state.tokens -= 1.0;
            } else {
                retryAfter = refillPerMs > 0 ? (int) Math.ceil(((1.0 - state.tokens) / refillPerMs) / 1000.0) : 1;
            }
            int remaining = (int) Math.floor(state.tokens);
            int resetSec = refillPerMs > 0 && state.tokens < capacity
                    ? (int) Math.ceil(((capacity - state.tokens) / refillPerMs) / 1000.0)
                    : 0;
            return RateLimitDecision.fromPolicy(policy, allowed, capacity, remaining, resetSec, retryAfter, MODE);
        }
    }

    private RateLimitDecision evalSlidingWindow(
            RateLimitPolicy policy, String key, int maxReq, long windowMs, long nowMs) {
        Deque<Long> deque = slidingLogs.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            long cutoff = nowMs - windowMs;
            while (!deque.isEmpty() && deque.peekFirst() <= cutoff) {
                deque.pollFirst();
            }
            if (deque.size() < maxReq) {
                deque.addLast(nowMs);
                int remaining = maxReq - deque.size();
                return RateLimitDecision.fromPolicy(policy, true, maxReq, remaining, (int) (windowMs / 1000L), 0, MODE);
            }
            long oldest = deque.peekFirst() != null ? deque.peekFirst() : nowMs;
            int retryAfter = (int) Math.max(1L, (long) Math.ceil(((oldest + windowMs) - nowMs) / 1000.0));
            return RateLimitDecision.fromPolicy(policy, false, maxReq, 0, retryAfter, retryAfter, MODE);
        }
    }

    private RateLimitDecision evalFixedWindow(
            RateLimitPolicy policy, String key, int maxReq, int windowSec, long nowMs) {
        long epochSec = nowMs / 1000L;
        long bucket = epochSec / windowSec;
        int remainingSec = (int) (windowSec - (epochSec % windowSec));
        FixedState state = fixedCounters.computeIfAbsent(key, k -> new FixedState(bucket, 0));
        synchronized (state) {
            if (state.bucket != bucket) {
                state.bucket = bucket;
                state.count = 0;
            }
            state.count++;
            if (state.count <= maxReq) {
                return RateLimitDecision.fromPolicy(policy, true, maxReq, maxReq - state.count, remainingSec, 0, MODE);
            }
            return RateLimitDecision.fromPolicy(policy, false, maxReq, 0, remainingSec, remainingSec, MODE);
        }
    }

    private RateLimitDecision evalLeakyBucket(
            RateLimitPolicy policy, String key, int maxReq, int burst, long windowMs, long nowMs) {
        int capacity = maxReq + burst;
        double leakPerMs = (double) maxReq / (double) windowMs;
        LeakyState state = leakyBuckets.computeIfAbsent(key, k -> new LeakyState(0.0, nowMs));
        synchronized (state) {
            long elapsed = Math.max(0L, nowMs - state.lastLeakMs);
            state.water = Math.max(0.0, state.water - elapsed * leakPerMs);
            state.lastLeakMs = nowMs;

            boolean allowed = (state.water + 1.0) <= capacity;
            int retryAfter = 0;
            if (allowed) {
                state.water += 1.0;
            } else {
                double overflow = (state.water + 1.0) - capacity;
                retryAfter = leakPerMs > 0 ? (int) Math.ceil((overflow / leakPerMs) / 1000.0) : 1;
            }
            int remaining = Math.max(0, (int) Math.floor(capacity - state.water));
            int resetSec = leakPerMs > 0 && state.water > 0
                    ? (int) Math.ceil((state.water / leakPerMs) / 1000.0)
                    : 0;
            return RateLimitDecision.fromPolicy(policy, allowed, capacity, remaining, resetSec, retryAfter, MODE);
        }
    }
}
