package io.flowguard.ratelimit;

import io.flowguard.domain.entity.RateLimitPolicy;

public record RateLimitDecision(
        boolean allowed,
        boolean shadowExceeded,
        int limit,
        int remaining,
        int resetSeconds,
        int retryAfterSeconds,
        String algorithm,
        String policyCode,
        String policyName,
        String limiterMode
) {
    public static RateLimitDecision allowUnthrottled(String mode) {
        return new RateLimitDecision(true, false, Integer.MAX_VALUE, Integer.MAX_VALUE, 0, 0, "NONE", "none", "Unthrottled", mode);
    }

    public static RateLimitDecision fromPolicy(
            RateLimitPolicy policy,
            boolean allowed,
            int limit,
            int remaining,
            int resetSeconds,
            int retryAfterSeconds,
            String limiterMode) {
        boolean isShadow = policy.getStatus() == RateLimitPolicy.PolicyStatus.SHADOW;
        boolean effectiveAllowed = isShadow || allowed;
        boolean shadowTripped = isShadow && !allowed;
        return new RateLimitDecision(
                effectiveAllowed,
                shadowTripped,
                limit,
                Math.max(0, remaining),
                Math.max(0, resetSeconds),
                Math.max(0, retryAfterSeconds),
                policy.getAlgorithm().name(),
                policy.getPolicyCode(),
                policy.getName(),
                limiterMode
        );
    }
}
