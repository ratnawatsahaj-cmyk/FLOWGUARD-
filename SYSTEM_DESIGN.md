# FLOWGUARD — System Design & Scalability Engineering Notes

## 1. Problem Statement & Core Requirements
- **Functional**: Multi-scope distributed rate limiting (Endpoint, User/API Key, IP CIDR, Plan) across 4 algorithms, full CRUD policies with live enforcement, JWT + API key auth, real-time event streaming, analytics rollups, statistical anomaly detection, incident lifecycle management, audit trail, and AI operational assistant.
- **Non-Functional**:
  - Low rate-limit check latency (< 2 ms in-region Redis Lua round-trip)
  - Zero cross-node race conditions under concurrent burst load
  - Async decoupling so telemetry storage spikes never stall API gateway responses
  - Graceful, explicit degradation if Redis, Kafka, or Gemini becomes unreachable

---

## 2. Why Redis Lua Scripts Over Java `synchronized` / `ConcurrentHashMap`
1. **Cluster Consistency**: A Java `ConcurrentHashMap` tracks requests only per JVM pod. Behind a 4-pod load balancer, a `20 req/min` policy would accidentally allow `80 req/min` (`4 x 20`) and behave unpredictably under round-robin routing.
2. **Atomicity Without Distributed Locks**: Using Redis `GET` followed by `SET` introduces check-then-act races under concurrent requests. Redis executes Lua scripts atomically on its single-threaded command processor, eliminating lost updates in one network round-trip (`EVALSHA`).
3. **Failure Mode Trade-off (`FlowguardProperties.RedisFailureMode`)**:
   - `DEGRADED_LOCAL`: Preserves availability and local protection while stamping `X-Flowguard-Limiter-Mode: degraded-local-fallback` so operators immediately notice cross-node enforcement is degraded.
   - `FAIL_OPEN`: Prioritizes availability for non-critical public APIs.
   - `FAIL_CLOSED`: Prioritizes strict security/cost protection (e.g., expensive AI inference or payment APIs).

---

## 3. Rate-Limiting Algorithm Comparison

| Algorithm | Implementation | Burst Handling | Memory Footprint | Best Use Case in FLOWGUARD |
|---|---|---|---|---|
| **Token Bucket** | `token_bucket.lua` (Redis Hash: `tokens`, `lastRefillMs`) | Allows controlled burst up to `maxRequests + burstCapacity` | `O(1)` per identity | `/api/v1/payments` (`pol-1`) where short bursts are legitimate |
| **Sliding Window Log** | `sliding_window.lua` (Redis `ZSET` scored by epoch ms) | Strict cap across any rolling window (prevents boundary double-bursts) | `O(N)` timestamps per window | `/api/v1/auth/login` (`pol-2`) brute-force & credential stuffing shield |
| **Fixed Window Counter** | `fixed_window.lua` (`INCR` + `EXPIRE` per bucket) | Allows up to 2x across exact boundary edge | `O(1)` integer counter | `Free Tier Global Quota` (`pol-3`) ultra-low memory quota |
| **Leaky Bucket** | `leaky_bucket.lua` (Redis Hash: `water`, `lastLeakMs`) | Smooths bursts into steady drain rate | `O(1)` per identity | `/api/v1/analytics` (`pol-4`) protecting downstream workers |

---

## 4. Event-Driven Ingestion, Idempotency & Backpressure
- **Non-Blocking Hot Path**: `GatewayRequestProcessor` invokes `@Async TrafficEventProducer.publish(...)`, keeping database inserts and anomaly checks off the client HTTP thread.
- **Partition Affinity**: Kafka producer keys messages by `event.endpoint()`, ensuring events for the same endpoint arrive in order at a single consumer partition worker and avoiding row lock contention on `analytics_buckets`.
- **Idempotency**: Every event carries a unique `request_id`. `TrafficEventProcessor` verifies `existsByRequestId` before persisting `traffic_events` or incrementing `analytics_buckets`, preventing duplicate counts during Kafka at-least-once redelivery.

---

## 5. Statistical Anomaly Detection vs. Heavyweight ML
Instead of introducing an uncalibrated black-box ML dependency before baseline telemetry stabilizes, `AnomalyDetectionService` uses explainable **Z-score + ratio thresholds**:
- Minimum sample guard (`minSamples = 10` within trailing 5 minutes) avoids false alarms on low-volume endpoints.
- Sample standard deviation (`meanAndStdDev`) + Z-score (`z >= 2.2` combined with `latencyMs > 220`), `blockedRatio >= 25%`, or `errorRatio >= 15%`.
- Cooldown window (`2 minutes` per endpoint) + open-incident deduplication (`findFirstByEndpointAndStatusNotOrderByDetectedAtDesc`) prevents incident storms.

---

## 6. Evolving the Modular Monolith into Microservices
When horizontal scale requires independent deployment:
1. **Edge Gateway + Rate Limiter Service**: Extract `gateway/` + `ratelimit/` + `lua/` backed by Redis Cluster + a lightweight read replica / policy cache pushed via Kafka/Redis PubSub.
2. **Telemetry & Anomaly Service**: Extract `events/` + `AnomalyDetectionService` consuming `flowguard.traffic.events` into TimescaleDB/ClickHouse or partitioned PostgreSQL.
3. **Control Plane & Copilot Service**: Keep RBAC, Policy CRUD, Billing Plans, Incidents, Audit Logs, and Gemini orchestration in the core control plane.
