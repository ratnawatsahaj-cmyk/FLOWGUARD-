# FLOWGUARD — 60-Day Full-Stack & Distributed Systems Learning Roadmap (3 Hours / Day)

This curriculum uses **FLOWGUARD** as your live engineering codebase across **12 weeks / 60 days** (`~180 hours` total, 3 hours/day):
- **Hour 1**: Concept theory, why it exists, real-world production example
- **Hour 2**: Reading & tracing the exact FLOWGUARD implementation files
- **Hour 3**: Hands-on coding assignment, debugging scenario, & interview recall

---

## Phase 1 (Days 1–10): Enterprise Spring Boot 3.4 & Relational Data Engineering

### Days 1–3: Spring Boot Configuration, Clean Packaging & Flyway Migrations
- **Concept**: Type-safe configuration binding (`@ConfigurationProperties`), database schema versioning with Flyway (`V1__init_schema.sql`, `V2__seed_data.sql`), and Hibernate `ddl-auto: validate`.
- **Why**: Prevents drift between JPA entity annotations and SQL schemas across dev, CI, and production.
- **Real-World Example**: Fintech teams running `ddl-auto: validate` in production so missing columns fail startup cleanly instead of mutating live tables unpredictably.
- **Project Files**: [`backend/pom.xml`](backend/pom.xml), [`FlowguardProperties.java`](backend/src/main/java/io/flowguard/config/FlowguardProperties.java), [`V1__init_schema.sql`](backend/src/main/resources/db/migration/V1__init_schema.sql), [`V2__seed_data.sql`](backend/src/main/resources/db/migration/V2__seed_data.sql), [`application.yml`](backend/src/main/resources/application.yml).
- **Hands-On Exercise**: Add a `webhook_url` column via `V3__add_webhook_url.sql`, map it in `WorkspaceSetting.java`, expose it in `WorkspaceSettingsDto`, and verify `mvn test` passes schema validation.
- **Common Mistake**: Editing `V1__init_schema.sql` after it has already executed on a persistent DB (triggers Flyway checksum mismatch).
- **Debugging Scenario**: App fails with `Schema-validation: missing column`. Verify Flyway SQL column naming (`snake_case`) matches `@Column(name=...)`.

### Days 4–6: JPA Entities, Repositories, DTO Records & Global Exception Handling
- **Concept**: Separating persistence entities (`domain/entity/`) from immutable Java `record` DTOs (`dto/`), Bean Validation (`@Valid`, `@Min`, `@NotBlank`), and `@RestControllerAdvice`.
- **Why**: Prevents leaking internal password hashes or entity relationships and guarantees deterministic JSON error envelopes with `correlationId`.
- **Project Files**: [`RateLimitPolicy.java`](backend/src/main/java/io/flowguard/domain/entity/RateLimitPolicy.java), [`PolicyDtos.java`](backend/src/main/java/io/flowguard/dto/PolicyDtos.java), [`GlobalExceptionHandler.java`](backend/src/main/java/io/flowguard/exception/GlobalExceptionHandler.java).
- **Assignment**: Trace how sending `maxRequests: 0` produces HTTP `400` with field error details.

### Days 7–10: Spring Security, BCrypt, JWT & Refresh Token Rotation
- **Concept**: Stateless `SecurityFilterChain`, `BCryptPasswordEncoder`, HMAC-SHA256 JWT signing/verification, SHA-256 refresh token hashing + rotation, and `@PreAuthorize("hasRole('ADMIN')")`.
- **Project Files**: [`SecurityConfig.java`](backend/src/main/java/io/flowguard/config/SecurityConfig.java), [`JwtService.java`](backend/src/main/java/io/flowguard/security/JwtService.java), [`JwtAuthenticationFilter.java`](backend/src/main/java/io/flowguard/security/JwtAuthenticationFilter.java), [`AuthService.java`](backend/src/main/java/io/flowguard/service/AuthService.java), [`AuthAndSecurityIntegrationTest.java`](backend/src/test/java/io/flowguard/security/AuthAndSecurityIntegrationTest.java).
- **Debugging Scenario**: Why does CORS block `Retry-After` or `X-RateLimit-Remaining` in browser `fetch()` unless listed in `exposedHeaders`? Inspect `SecurityConfig.corsConfigurationSource()`.

---

## Phase 2 (Days 11–25): Distributed Rate Limiting & API Gateway Engineering

### Days 11–14: Token Bucket & Leaky Bucket (Redis Hash + Atomic Lua)
- **Concept**: Refill math `tokens = min(capacity, tokens + elapsed * refillPerMs)` vs. drain math `water = max(0, water - elapsed * leakPerMs)`, executed atomically inside Redis Lua scripts.
- **Project Files**: [`token_bucket.lua`](backend/src/main/resources/lua/token_bucket.lua), [`leaky_bucket.lua`](backend/src/main/resources/lua/leaky_bucket.lua), [`RedisConfig.java`](backend/src/main/java/io/flowguard/config/RedisConfig.java).
- **Assignment**: Calculate exact Redis `PEXPIRE` TTL and `Retry-After` ceiling rounding in `token_bucket.lua`.

### Days 15–18: Sliding Window Log (`ZSET`) & Fixed Window Counter (`INCR`)
- **Concept**: Eliminating fixed-window boundary burst spikes (2x limit across minute edge) using Redis `ZREMRANGEBYSCORE` + `ZCARD` + `ZADD` in [`sliding_window.lua`](backend/src/main/resources/lua/sliding_window.lua) vs. `O(1)` counting in [`fixed_window.lua`](backend/src/main/resources/lua/fixed_window.lua).
- **Project Files**: [`RedisRateLimiterEngine.java`](backend/src/main/java/io/flowguard/ratelimit/RedisRateLimiterEngine.java), [`RateLimiterEngineTest.java`](backend/src/test/java/io/flowguard/ratelimit/RateLimiterEngineTest.java).
- **Hands-On Exercise**: Run `sharedRedisStateEnforcesExactCombinedCapAcrossTwoBackendInstances` and explain why `{nowMs}-{requestId}` avoids `ZSET` member collisions.

### Days 19–22: Policy Matching, Failure Modes & Shadow Mode
- **Concept**: Specificity ranking (`specificityScore`), scope resolution (`IP`, `USER`, `PLAN`, `ENDPOINT`), `SHADOW` dry-run mode, and `FAIL_OPEN` / `FAIL_CLOSED` / `DEGRADED_LOCAL`.
- **Project Files**: [`DistributedRateLimiterService.java`](backend/src/main/java/io/flowguard/ratelimit/DistributedRateLimiterService.java), [`DegradedLocalRateLimiter.java`](backend/src/main/java/io/flowguard/ratelimit/DegradedLocalRateLimiter.java), [`RateLimitDecision.java`](backend/src/main/java/io/flowguard/ratelimit/RateLimitDecision.java).

### Days 23–25: 10-Step API Gateway Lifecycle & Correlation Tracing
- **Concept**: SLF4J `MDC`, safe identity extraction (`X-API-Key` SHA-256 hash lookup without logging raw keys), latency measurement with `System.nanoTime()`, HTTP `429` contract, and `scripts/traffic-simulator.mjs`.
- **Project Files**: [`CorrelationIdFilter.java`](backend/src/main/java/io/flowguard/security/CorrelationIdFilter.java), [`GatewayRequestProcessor.java`](backend/src/main/java/io/flowguard/gateway/GatewayRequestProcessor.java), [`GatewayDemoController.java`](backend/src/main/java/io/flowguard/gateway/GatewayDemoController.java).

---

## Phase 3 (Days 26–38): Event-Driven Telemetry, Analytics & Statistical Anomaly Detection

### Days 26–30: Apache Kafka Producer/Consumer & Idempotent Ingestion
- **Concept**: Non-blocking `@Async` event emission, partition-key affinity (`event.endpoint()`), trusted deserialization packages, and `request_id` deduplication for at-least-once delivery.
- **Project Files**: [`TrafficEventMessage.java`](backend/src/main/java/io/flowguard/events/TrafficEventMessage.java), [`TrafficEventProducer.java`](backend/src/main/java/io/flowguard/events/TrafficEventProducer.java), [`TrafficEventConsumer.java`](backend/src/main/java/io/flowguard/events/TrafficEventConsumer.java), [`TrafficEventProcessor.java`](backend/src/main/java/io/flowguard/events/TrafficEventProcessor.java).

### Days 31–34: Pre-Aggregated Analytics Buckets & Percentile Queries
- **Concept**: Writing minute-level rollups (`analytics_buckets`) alongside raw events (`traffic_events`), computing P50/P95/P99 latency and CSV exports cleanly.
- **Project Files**: [`AnalyticsService.java`](backend/src/main/java/io/flowguard/service/AnalyticsService.java), [`AnalyticsController.java`](backend/src/main/java/io/flowguard/controller/AnalyticsController.java).

### Days 35–38: Z-Score Anomaly Detection & Incident Automation
- **Concept**: Sample mean & standard deviation (`meanAndStdDev`), minimum sample guards, Z-score thresholds, cooldown windows, auto-incident creation, and human-in-the-loop AI recommendation approval.
- **Project Files**: [`AnomalyDetectionService.java`](backend/src/main/java/io/flowguard/service/AnomalyDetectionService.java), [`IncidentService.java`](backend/src/main/java/io/flowguard/service/IncidentService.java), [`AnalyticsAnomalyIncidentGeminiTest.java`](backend/src/test/java/io/flowguard/intelligence/AnalyticsAnomalyIncidentGeminiTest.java).

---

## Phase 4 (Days 39–48): Gemini Function Calling & React Full-Stack Integration

### Days 39–43: Gemini API Function Calling & Secure AI Architecture
- **Concept**: Multi-turn tool declarations (`functionDeclarations` / `functionCall` / `functionResponse`), keeping `GEMINI_API_KEY` strictly server-side, prompt guardrails against auto-mutating production policies, and telemetry-grounded fallback.
- **Project Files**: [`GeminiAssistantService.java`](backend/src/main/java/io/flowguard/service/GeminiAssistantService.java), [`GeminiController.java`](backend/src/main/java/io/flowguard/controller/GeminiController.java), [`GeminiAssistantPage.tsx`](src/pages/GeminiAssistantPage.tsx).

### Days 44–48: React 19, TypeScript, Single-Flight JWT Refresh & State Sync
- **Concept**: Deduplicating concurrent `401` token refreshes (`refreshPromise` in `src/api/client.ts`), preserving hash-based routing (`src/App.tsx`), explicit offline demo mode separation, and live UI polling.
- **Project Files**: [`src/api/client.ts`](src/api/client.ts), [`src/context/FlowguardContext.tsx`](src/context/FlowguardContext.tsx), [`src/components/AppShell.tsx`](src/components/AppShell.tsx), [`src/pages/RateLimitingPage.tsx`](src/pages/RateLimitingPage.tsx).

---

## Phase 5 (Days 49–60): Observability, Dockerization, Testing & Interview Mastery

### Days 49–53: Micrometer, Prometheus & Grafana Dashboards
- **Concept**: Instrumenting counters (`flowguard.ratelimit.decisions`) and timers (`flowguard.gateway.request.latency`), scraping `/actuator/prometheus`, and provisioning Grafana dashboards.
- **Project Files**: [`observability/prometheus.yml`](observability/prometheus.yml), [`observability/grafana/dashboards/flowguard-dashboard.json`](observability/grafana/dashboards/flowguard-dashboard.json).

### Days 54–57: Multi-Stage Dockerfiles, Nginx Proxy & Kafka KRaft Compose
- **Concept**: Layer caching (`pom.xml` dependency prefetch, Vite build -> Nginx Alpine), `depends_on: condition: service_healthy`, and reverse proxying `/api` + `/gateway` without CORS friction.
- **Project Files**: [`docker-compose.yml`](docker-compose.yml), [`backend/Dockerfile`](backend/Dockerfile), [`Dockerfile.frontend`](Dockerfile.frontend), [`nginx.conf`](nginx.conf).

### Days 58–60: End-to-End Verification, Trade-Offs & Mock Interviews
- **Revision Checklist**: Can you whiteboard FLOWGUARD's 10-step gateway flow, write `token_bucket.lua` from memory, explain Z-score anomaly triggers, defend the modular monolith boundary, and live-demo `200 OK -> 429 Too Many Requests`? Proceed through [`INTERVIEW_PREPARATION.md`](INTERVIEW_PREPARATION.md).
