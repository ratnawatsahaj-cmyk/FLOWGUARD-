# FLOWGUARD — End-to-End Request Lifecycle

This document traces the exact execution paths through the FLOWGUARD API Gateway (`GatewayRequestProcessor.java`) for both **Allowed (`200 OK`)** and **Rate-Limited (`429 Too Many Requests`)** requests.

---

## 1. Sequence Diagram (Allowed & Blocked Paths)

```mermaid
sequenceDiagram
    autonumber
    participant C as Client / Simulator
    participant CF as CorrelationIdFilter
    participant GP as GatewayRequestProcessor
    participant RL as DistributedRateLimiterService
    participant Redis as Redis (Lua Script)
    participant Kafka as Kafka / Async Fallback
    participant DB as PostgreSQL / H2
    participant Anom as AnomalyDetectionService

    C->>CF: POST /gateway/v1/payments (X-API-Key or Bearer JWT)
    CF->>GP: Assign/propagate X-Correlation-Id into MDC
    GP->>GP: Resolve identity (API Key SHA-256 hash / JWT / userId) & plan
    GP->>RL: checkRequest(env, endpoint, userCode, keyPrefix, ip, plan, reqId)
    RL->>DB: Load matching non-paused policies sorted by specificity
    RL->>Redis: EVALSHA token_bucket.lua / sliding_window.lua / fixed_window.lua / leaky_bucket.lua
    alt Tokens / Quota Available
        Redis-->>RL: [1, remaining, resetSec, 0]
        RL-->>GP: RateLimitDecision(allowed=true)
        GP->>GP: Execute upstream handler & measure latencyMs (Micrometer Timer)
        GP-->>Kafka: @Async publish(TrafficEventMessage)
        GP-->>C: HTTP 200 OK + X-RateLimit-* + X-Flowguard-Decision: ALLOWED
    else Quota Exhausted
        Redis-->>RL: [0, 0, resetSec, retryAfterSec]
        RL-->>GP: RateLimitDecision(allowed=false)
        GP-->>Kafka: @Async publish(TrafficEventMessage decision=BLOCKED, status=429)
        GP-->>C: HTTP 429 Too Many Requests + Retry-After + X-Flowguard-Decision: BLOCKED
    end
    Kafka->>DB: TrafficEventProcessor (idempotent on request_id) -> traffic_events & analytics_buckets
    DB->>Anom: Evaluate rolling sample (minSamples=10, Z-score, blockedRatio, errorRatio)
    opt Anomaly Detected (HIGH / CRITICAL)
        Anom->>DB: Save AnomalyRecord + auto-create Incident & Timeline entry
    end
```

---

## 2. Step-by-Step Walkthrough (10-Step Pipeline)

Implemented in `backend/src/main/java/io/flowguard/gateway/GatewayRequestProcessor.java`:

1. **Receive Request & Attach Correlation ID**: `CorrelationIdFilter` extracts or generates `X-Correlation-Id` (`fg-...`), stores it in SLF4J `MDC` (`[%X{correlationId}]`), and attaches it to the HTTP response header.
2. **Validate Authentication / API Key**: `resolveIdentity(...)` checks `overrideApiKey`, `overrideUserCode` (for controlled simulations), `X-API-Key` header (hashed via SHA-256 and matched against active non-expired `api_keys`), or `Authorization: Bearer <token>`.
3. **Identify Consumer & Subscription Plan**: Maps the resolved `AppUser` (`userCode`, `keyPrefix`, `SubscriptionPlan.code` such as `FREE`, `PRO`, `ENTERPRISE`), falling back to `anonymous / FREE` for unauthenticated demo traffic.
4. **Match Policy & Evaluate Distributed Rate Limit**: `DistributedRateLimiterService.checkRequest(...)` filters enabled (`status != PAUSED`) policies for the environment by endpoint prefix/exact/`All Endpoints`, plan scope, and IP subnet, picks the highest specificity score, builds the scoped Redis identity key, and evaluates the Lua script in `RedisRateLimiterEngine` (or configured failure mode if Redis is unreachable).
5. **Allow, Shadow, or Reject (`HTTP 429`)**:
   - If `status == SHADOW`: `RateLimitDecision.fromPolicy` sets `allowed = true` and `shadowExceeded = !rawAllowed` (`X-Flowguard-Decision: SHADOW_EXCEEDED`).
   - If `allowed == false`: returns HTTP `429 Too Many Requests` with `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining: 0`, `X-RateLimit-Reset`, `X-Flowguard-Policy`, `X-Flowguard-Algorithm`, `X-Flowguard-Limiter-Mode`, and JSON error body.
6. **Forward Allowed Request to Upstream Handler**: Allowed calls run the upstream demo handler (`mapServiceSlug(logicalEndpoint)`) and return HTTP `200 OK` with decision metadata.
7. **Measure Latency**: Elapsed nanoseconds from request entry are converted to milliseconds (`Math.max(1L, ...)`) and recorded on Micrometer timer `flowguard.gateway.request.latency`.
8. **Structured Logging**: Logs `method`, `endpoint`, `user`, `status`, `decision`, `latencyMs`, and `mode` with correlation ID — **never logging raw API keys, Bearer JWTs, or passwords**.
9. **Publish Traffic Event Asynchronously**: `TrafficEventProducer.publish(TrafficEventMessage)` runs `@Async` so event persistence/Kafka latency never blocks the HTTP response.
10. **Downstream Ingestion & Anomaly Detection**: `TrafficEventConsumer` (or local async fallback when Kafka is disabled/unavailable) invokes `TrafficEventProcessor.processEvent(...)`, which deduplicates by `request_id`, writes `traffic_events`, increments `analytics_buckets` + usage/blocked counters, and triggers `AnomalyDetectionService.evaluateAfterEvent(...)`.
