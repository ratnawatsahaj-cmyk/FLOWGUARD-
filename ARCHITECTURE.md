# FLOWGUARD — System Architecture

## 1. Architectural Style & Honest Service Topology

FLOWGUARD is built as a **clean modular monolith in Spring Boot 3.4.5** (`backend/src/main/java/io/flowguard`) fronted by a **React + TypeScript + Vite SPA** (`src/`) and backed by **PostgreSQL 16**, **Redis 7**, **Apache Kafka (KRaft)**, **Prometheus**, and **Grafana**.

Why a **modular monolith** instead of premature empty microservices?
- Shared domain entities (`RateLimitPolicy`, `AppUser`, `SubscriptionPlan`, `ApiKey`, `Incident`, `AuditLog`) maintain strong ACID consistency via Flyway + PostgreSQL in one transaction boundary.
- Package boundaries (`gateway`, `ratelimit`, `events`, `service`, `controller`) are strictly decoupled behind interfaces (`RateLimiterStrategy`, `TrafficEventProducer`, `TrafficEventProcessor`), so extracting the **Gateway + Rate Limiter** or **Analytics + Anomaly Consumer** into standalone deployable services requires moving only the package and exposing HTTP/Kafka contracts.
- The **Microservices Observability** screen (`src/pages/MicroservicesPage.tsx`) reflects live probe status from `MicroserviceHealthService` (`PostgreSQL`, `Redis`, `Kafka`, `Gemini API`, and the 8 logical platform components).

---

## 2. High-Level System Architecture

```mermaid
flowchart LR
    User["Admin / Consumer Client"] -->|"HTTPS / HTTP"| Nginx["Frontend SPA (React + Vite / Nginx)"]
    Nginx -->|"/api/v1/* & /gateway/v1/*"| Corr["CorrelationIdFilter (MDC)"]
    Corr --> Sec["SecurityConfig + JwtAuthenticationFilter"]

    subgraph SpringBoot["FLOWGUARD Control Plane & Gateway (Spring Boot 3.4.5)"]
        Sec -->|"Control Plane REST"| Ctrl["12 REST Controllers (/api/v1/*)"]
        Sec -->|"Traffic Path"| GW["GatewayRequestProcessor (10-step pipeline)"]

        GW --> RL["DistributedRateLimiterService"]
        RL -->|"Primary"| RedisEng["RedisRateLimiterEngine (Lua Scripts)"]
        RL -->|"Explicit Fallback"| LocalLim["DegradedLocalRateLimiter"]

        GW -->|"Non-blocking @Async"| Prod["TrafficEventProducer"]
        Prod -->|"When Kafka healthy"| KafkaTopic["Kafka Topic: flowguard.traffic.events"]
        KafkaTopic --> Cons["TrafficEventConsumer"]
        Prod -.->|"Dev / Kafka-down fallback"| Proc["TrafficEventProcessor (Idempotent)"]
        Cons --> Proc

        Proc --> Anom["AnomalyDetectionService (Z-Score & Ratios)"]
        Anom -->|"HIGH/CRITICAL"| IncSvc["IncidentService (Auto-Create + Timeline)"]

        Ctrl --> Gemini["GeminiAssistantService (Function Calling)"]
        Ctrl --> CoreSvc["Auth, Policy, User, ApiKey, Analytics, Audit, Settings Services"]
    end

    RedisEng -->|"Atomic Lua Eval"| Redis[("Redis 7")]
    CoreSvc -->|"Spring Data JPA + Flyway"| PG[("PostgreSQL 16 (or H2 local)")]
    Proc --> PG
    Gemini -->|"HTTPS (Backend Key Only)"| GemAPI["Google Gemini API"]
    SpringBoot -->|"/actuator/prometheus"| Prom["Prometheus"] --> Graf["Grafana Dashboard"]
```

---

## 3. Distributed Rate-Limiting Architecture

All backend instances share rate-limiting counters in **Redis 7** using atomic server-side **Lua scripts** (`backend/src/main/resources/lua/*.lua`) executed via `StringRedisTemplate.execute(...)`:

1. **`token_bucket.lua`** (`fg:rl:tb:{policyCode}:{identity}`): Stores `tokens` and `lastRefillMs` in a Redis Hash; atomically refills elapsed tokens up to `maxRequests + burstCapacity` and decrements by 1.
2. **`sliding_window.lua`** (`fg:rl:sw:{policyCode}:{identity}`): Uses a Redis Sorted Set (`ZSET`) scored by epoch milliseconds; atomically calls `ZREMRANGEBYSCORE`, checks `ZCARD`, and adds unique member `{nowMs}-{requestId}` if under limit.
3. **`fixed_window.lua`** (`fg:rl:fw:{policyCode}:{identity}:{bucket}`): Uses `INCR` + conditional `EXPIRE` for exact fixed time buckets.
4. **`leaky_bucket.lua`** (`fg:rl:lb:{policyCode}:{identity}`): Models queue depth `water` leaking continuously at `maxRequests / windowMs`.

### Multi-Instance Shared State
Because every Redis Lua script executes atomically on the single-threaded Redis command loop, Instance A and Instance B evaluating the same key cannot race (`check-then-decrement` race is eliminated).

### Explicit Redis Failure Handling (`flowguard.rate-limit.redis-failure-mode`)
- `DEGRADED_LOCAL`: Falls back to `DegradedLocalRateLimiter` (single-node in-memory fallback) and stamps `X-Flowguard-Limiter-Mode: degraded-local-fallback` on every response + `limiterMode: degraded_local` on `/api/v1/system/status`.
- `FAIL_OPEN`: Allows requests (`X-Flowguard-Limiter-Mode: redis-unavailable-fail-open`).
- `FAIL_CLOSED`: Rejects requests with HTTP 429 (`X-Flowguard-Limiter-Mode: redis-unavailable-fail-closed`).

---

## 4. Database & Persistence Model

Schema is managed by **Flyway** (`V1__init_schema.sql`, `V2__seed_data.sql`) across 13 core tables:
- Identity & Access: `subscription_plans`, `app_users`, `refresh_tokens`, `api_keys`
- Enforcement & Telemetry: `rate_limit_policies`, `traffic_events`, `analytics_buckets`
- Intelligence & Operations: `anomaly_records`, `incidents`, `incident_timeline_entries`, `ai_recommendations`
- Governance & Observability: `registered_services`, `audit_logs`, `workspace_settings`

---

## 5. Security Architecture

- **Passwords**: BCrypt (`strength = 10`).
- **Access Tokens**: Short-lived HMAC-SHA256 JWT (`Authorization: Bearer <token>`, default 15 min) carrying `sub`, `uid`, `role`, `plan`.
- **Refresh Tokens**: Opaque random secret stored hashed (SHA-256) in `refresh_tokens`; rotated on every `/api/v1/auth/refresh` and revoked on `/api/v1/auth/logout`.
- **API Keys**: Generated with `fg_live_<prefix>_<secret>`, hashed via SHA-256 (`CryptoHashUtil.sha256Hex`) before DB storage; raw secrets are returned **once** upon creation/rotation and never stored in plaintext or logged.
- **RBAC**: Enforced with Spring Security `@PreAuthorize("hasRole('ADMIN')")` on mutating control-plane endpoints (`POST/PUT/PATCH/DELETE /api/v1/policies`, user mutations, key rotate/revoke, AI approvals, incident mutations, audit logs, settings).
- **Gemini Key Protection**: `GEMINI_API_KEY` stays exclusively in Spring Boot (`GeminiAssistantService`). The browser only calls `/api/v1/gemini/chat`.
