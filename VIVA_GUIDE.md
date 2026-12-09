# FLOWGUARD — Project Explanation & Viva Examination Guide

## 1. Two-Minute Project Pitch (For Evaluators & Interviewers)

> **FLOWGUARD** is an **AI-Powered Distributed Rate Limiting and Intelligent API Traffic Management Platform** built with **React 19 + TypeScript** on the frontend and **Spring Boot 3.4.5 (Java 21 target)** on the backend, designed for **PostgreSQL 16 (Flyway)**, **Redis 7 (atomic Lua scripts)**, **Apache Kafka**, and **Prometheus/Grafana**.
>
> Unlike toy rate limiters that rely on single-JVM `HashMap` counters, FLOWGUARD executes atomic **Lua scripts (`token_bucket.lua`, `sliding_window.lua`, `fixed_window.lua`, `leaky_bucket.lua`)** in Redis so multiple backend instances share exact rate-limit state without race conditions. Requests pass through a **10-step gateway lifecycle** (`CorrelationIdFilter`, `X-API-Key` SHA-256 verification / JWT validation, specificity-ranked policy matching, `HTTP 429` + `Retry-After` enforcement, `@Async` event emission). Events feed a **minute-bucket analytics aggregator** and a **statistical Z-score anomaly detector** that automatically opens incidents. Finally, a **Google Gemini Operational Copilot** runs server-side function calling over live telemetry and proposes policy mitigations under strict human-in-the-loop admin approval.

---

## 2. What Is Real vs. Degraded Fallback vs. Infra-Dependent

Be 100% honest with examiners—this transparency is an engineering strength:

| Component | Implementation Status | Local Mode (`START_FLOWGUARD.bat`) | Full Docker Stack (`START_DOCKER.bat`) |
|---|---|---|---|
| Spring Boot REST APIs & JWT Security | **Real & Live** | Runs live on port `8080` | Runs live on port `8080` |
| Database & Flyway Migrations | **Real SQL Migrations** | H2 (`MODE=PostgreSQL` file/mem) | PostgreSQL 16 container |
| Rate-Limiting Algorithms (4 Lua scripts) | **Real** | Explicit `DEGRADED_LOCAL` fallback (`X-Flowguard-Limiter-Mode: degraded-local-fallback`) when Redis absent | Atomic Redis 7 Lua execution (`redis-distributed`) |
| Traffic Event Pipeline | **Real** | Async in-process fallback (`async-local-fallback`) | Apache Kafka 3.8 KRaft topic `flowguard.traffic.events` |
| Analytics, Anomaly Z-Score, Incidents, Audit Logs | **Real & Live** | Persisted across all API calls & simulator runs | Persisted in PostgreSQL |
| Historical Baseline Data | **Seeded + Live Tagged** | Initial `V2__seed_data.sql` + `DemoDataInitializer` (`SEED` badge) | Same (`LIVE` / `SIM` badges on new requests) |
| Gemini Copilot | **Real Backend Client** | Grounded backend telemetry fallback when `GEMINI_API_KEY` unset | Live Gemini `generateContent` tool calling when key provided |

---

## 3. Top 18 Viva Questions & Concise Model Answers

1. **What real problem does FLOWGUARD solve?**
   It protects backend APIs from abuse bursts, credential stuffing, and noisy neighbors by enforcing distributed rate limits consistently across servers, while giving SREs real-time visibility, anomaly detection, incident tracking, and AI-guided remediation.
2. **Why can't you just use a Java `ConcurrentHashMap` for rate limiting in production?**
   Each microservice replica has its own JVM heap. Behind a 4-node load balancer, a `20 req/min` limit becomes `80 req/min`, and round-robin traffic gets inconsistent decisions. Redis centralizes shared counters across nodes.
3. **Why execute Lua scripts inside Redis instead of `GET` followed by `SET` from Java?**
   Separate `GET` and `SET` commands suffer from TOCTOU race conditions under concurrent requests. Redis executes each Lua script atomically in its single-threaded event loop in one round-trip (`EVALSHA`).
4. **How do Token Bucket and Sliding Window differ?**
   *Token Bucket* allows controlled bursts up to `maxRequests + burstCapacity` while refilling steadily (`pol-1` on `/api/v1/payments`). *Sliding Window Log* uses a Redis `ZSET` of timestamps to enforce a strict rolling cap without boundary spikes (`pol-2` on `/api/v1/auth/login`).
5. **What prevents `ZSET` member collisions in `sliding_window.lua`?**
   The member string combines `nowMs + "-" + requestId`, so concurrent requests in the same millisecond never overwrite one another.
6. **What happens when Redis goes down?**
   `DistributedRateLimiterService` catches `DataAccessException` and executes the configured `flowguard.rate-limit.redis-failure-mode`: `FAIL_OPEN`, `FAIL_CLOSED`, or `DEGRADED_LOCAL` (explicitly stamped via `X-Flowguard-Limiter-Mode: degraded-local-fallback`).
7. **Walk through your 10-step gateway request lifecycle.**
   Correlation ID (`MDC`) -> validate `X-API-Key`/JWT -> identify user & subscription plan -> match highest-specificity policy -> evaluate rate limit -> return `429` + `Retry-After` or execute upstream -> record latency (`nanoTime` + Micrometer) -> structured log without secrets -> publish `@Async` event -> return HTTP response.
8. **How are API keys stored safely?**
   Generated with `fg_live_<prefix>_<secret>`, hashed with `SHA-256` (`CryptoHashUtil.sha256Hex`) before saving `key_hash`. The raw secret is shown once at creation/rotation and never stored or logged.
9. **How does JWT authentication + refresh token revocation work?**
   `AuthService` verifies passwords with `BCrypt(10)`, issues short-lived HMAC-SHA256 access JWTs + rotating SHA-256 hashed refresh tokens in `refresh_tokens`. Every `/refresh` revokes the old token; `/logout` revokes active tokens immediately.
10. **How do you prevent concurrent `401` errors on the frontend from breaking token rotation?**
    `src/api/client.ts` uses a shared `refreshPromise` (single-flight lock) so concurrent failed API calls await one `/api/v1/auth/refresh` call.
11. **Why publish traffic events asynchronously (`@Async` / Kafka)?**
    Keeping PostgreSQL `INSERT`, minute-bucket updates, and anomaly math off the gateway request thread keeps API p99 latency low even during DB spikes.
12. **How does `TrafficEventProcessor` stay idempotent?**
    Each event carries a unique `requestId`. Before writing, `processEvent` checks `existsByRequestId(msg.requestId())` so Kafka at-least-once redeliveries never double-count analytics.
13. **How does anomaly detection work without a heavy Python ML server?**
    `AnomalyDetectionService` evaluates rolling 5-minute samples (`minSamples = 10`), computes sample mean, standard deviation, Z-score (`>= 2.2` with latency `> 220ms`), blocked ratio (`>= 25%`), and 5xx error ratio (`>= 15%`), auto-creating incidents with cooldown deduplication.
14. **Why keep `GEMINI_API_KEY` on the backend instead of calling `@google/genai` in React?**
    Never leak API secrets to browser bundles; keeping Gemini inside `GeminiAssistantService` secures the key, respects RBAC, and lets Gemini run validated read-only tool calls against live backend telemetry.
15. **How do you stop AI from making dangerous changes to live production rate limits?**
    All Gemini function declarations are read-only, system instructions prohibit auto-mutation, and `AiRecommendation` rows require an explicit `ADMIN` approval (`POST .../approve`) which also logs to `audit_logs`.
16. **Why use a modular monolith in Spring Boot rather than 8 separate Spring services?**
    Strong ACID integrity across users, policies, incidents, and audit logs without distributed-transaction overhead, while strict package boundaries (`gateway`, `ratelimit`, `events`) allow clean extraction later.
17. **How is database schema consistency enforced?**
    Flyway migrations (`V1__init_schema.sql`, `V2__seed_data.sql`) paired with `spring.jpa.hibernate.ddl-auto=validate` verify at boot that SQL tables and JPA entities match identically.
18. **How did you test multi-instance distributed rate limiting?**
    `RateLimiterEngineTest.sharedRedisStateEnforcesExactCombinedCapAcrossTwoBackendInstances` spins up two separate `RedisRateLimiterEngine` instances sharing one Redis backing store and proves combined traffic across both nodes blocks strictly at `maxRequests + 1`.
