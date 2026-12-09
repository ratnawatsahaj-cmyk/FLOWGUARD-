package io.flowguard.ratelimit;

import io.flowguard.domain.entity.RateLimitPolicy;

public interface RateLimiterStrategy {
    RateLimitDecision evaluate(RateLimitPolicy policy, String identityKey, String requestId);
}
