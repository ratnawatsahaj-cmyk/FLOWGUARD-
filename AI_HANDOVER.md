# FLOWGUARD — Complete Technical Handover Document (`AI_HANDOVER.md`)

This document enables any AI engineering assistant or developer to understand, run, debug, extend, and teach **FLOWGUARD** accurately from the workspace files alone without access to prior chat history.

---

## 1. Project Objective & Functionality
**FLOWGUARD — AI-Powered Distributed Rate Limiting & Intelligent API Traffic Management Platform** solves excessive API requests, credential stuffing/API abuse, backend overload, distributed single-node rate-limit inconsistencies, lack of traffic visibility, and slow incident investigation.

Core implemented capabilities:
- **15-Screen Dark Enterprise Control Plane** (React 19 + TypeScript + Tailwind CSS v4) with live polling, environment/time selectors, and explicit `Offline Demo Mode`.
- **Stateless JWT + BCrypt Auth & RBAC** (`ADMIN`, `USER`) with rotating SHA-256 hashed refresh tokens and logout revocation.
- **Distributed Redis Lua Rate-Limiting Engine** implementing Token Bucket, Sliding Window Log, Fixed Window Counter, and Leaky Bucket, with explicit `DEGRADED_LOCAL`, `FAIL_OPEN`, and `FAIL_CLOSED` failure modes.
- **10-Step API Gateway Pipeline** (`/gateway/v1/*`) enforcing policies, SHA-256 hashed `fg_live_*` API keys, HTTP `429` + `Retry-After`, `X-RateLimit-*` headers, and `@Async` event emission.
- **Kafka + Fallback Event Ingestion, Minute-Bucket Analytics, Statistical Z-Score Anomaly Detection & Auto-Incidents**.
- **Google Gemini Operational Copilot** (`GeminiAssistantService`) with 6 read-only backend telemetry tools and deterministic telemetry-grounded fallback.
- **Prometheus + Grafana** observability & Docker Compose multi-container deployment definitions.

---

## 2. Current Implementation Status
- **Backend**: Fully implemented (86 Java source files, 4 Lua scripts, 2 Flyway SQL migrations, 13 passing tests, packaged `backend/target/flowguard-backend-1.0.0.jar`).
- **Frontend**: Fully implemented across all 15 screens (`src/pages/`), API client (`src/api/client.ts`), and global context (`src/context/FlowguardContext.tsx`). CSS root-cause fix (`--spacing-xs..3xl` -> `--spacing-sp-xs..sp-3xl`) applied, `tsc --noEmit` & `vite build` pass cleanly.
- **Local Runtime (`local` profile)**: Verified live on `http://localhost:8080` (H2 PostgreSQL-mode DB + `DEGRADED_LOCAL` limiter + async local fallback) + `http://localhost:5173` (Vite dev proxy).
- **Full Docker Infrastructure**: Verified live on Windows 11 (`Docker Engine 29.10.1`, `Compose v5.8.1`) across all 5 CORE containers (`postgres`, `redis`, `kafka`, `backend`, `frontend`) using `~889.7 MiB` total RAM.
- **Live Cloud Deployment (`production` profile)**: Deployed at `https://flowguard-jout.onrender.com/` (GitHub `main`) backed by Render PostgreSQL 16 + Render Key Value Redis (`redis-distributed`), live Gemini 3.5 Flash Lite (`geminiConfigured=true`), and `FLOWGUARD_KAFKA_ENABLED=false` (`async-local-fallback`).
- **Latest Local Security Fixes (Pending User GitHub Push Approval)**: Fixed `SEC-01` API key IDOR (`ApiKeyService.resolveOwner`/`listForActor`), `SEC-02` registration `ENTERPRISE` clamp (`AuthService`), `SEC-03` `@PreAuthorize("hasRole('ADMIN')")` on `/traffic/simulate`, and `SEC-04` Gemini prompt `@Size(max=2000)`. See `SECURITY_AUDIT.md` and `FINAL_QA_REPORT.md`.

---

## 3. Exact Technology Stack & Dependency Versions

| Layer | Technology & Version (from `pom.xml` / `package.json` / `docker-compose.yml`) |
|---|---|
| Frontend | React `^19.0.1`, React DOM `^19.0.1`, TypeScript `^7.0.2`, Vite `^8.3.0`, `@tailwindcss/vite` `^4.3.3`, Tailwind CSS `^4.3.3`, `esbuild` `^0.28.0`, `lucide-react` `^0.546.0` |
| Backend Runtime | Spring Boot `3.4.5`, Java compiler `--release 21` (compiled & tested on Oracle JDK 26), Maven `3.9.16` |
| Security & Auth | Spring Security, `io.jsonwebtoken:jjwt-*` `0.12.6`, `BCryptPasswordEncoder(10)`, SHA-256 (`CryptoHashUtil`) |
| Persistence | Spring Data JPA / Hibernate (`ddl-auto: validate`), Flyway (`flyway-core`, `flyway-database-postgresql`), PostgreSQL `16-alpine` (Docker) / H2 runtime fallback |
| Distributed Limiter & Messaging | `spring-boot-starter-data-redis` (Lettuce + Redis `7-alpine` Lua scripts), `spring-kafka` (Apache Kafka `3.8.0` KRaft) |
| Observability & AI | `spring-boot-starter-actuator`, `micrometer-registry-prometheus`, `prom/prometheus:v2.54.1`, `grafana/grafana:11.2.0`, Google Gemini REST (`gemini-3.5-flash-lite` via `RestClient`) |

---

## 4. Complete Project Architecture
FLOWGUARD is structured as a **clean modular monolith** (`io.flowguard`):
- **Edge/Gateway Path**: `CorrelationIdFilter` -> `SecurityConfig` + `JwtAuthenticationFilter` -> `GatewayDemoController` -> `GatewayRequestProcessor` -> `DistributedRateLimiterService` -> (`RedisRateLimiterEngine` or `DegradedLocalRateLimiter`) -> `@Async TrafficEventProducer` -> Kafka (`flowguard.traffic.events`) / `TrafficEventConsumer` -> idempotent `TrafficEventProcessor` -> PostgreSQL + `AnomalyDetectionService` -> `IncidentService`.
- **Control Plane Path**: React SPA -> Nginx/Vite proxy -> 12 REST Controllers -> Services -> Repositories -> PostgreSQL/H2.
- **Why modular monolith**: Preserves ACID transactions across `app_users`, `rate_limit_policies`, `api_keys`, `incidents`, and `audit_logs`, while strict package isolation allows extracting `gateway/` + `ratelimit/` or `events/` into standalone services cleanly.

---

## 5. Directory Structure & Key Files

```text
FLOWGUARD-main/
├── src/                               # React SPA (preserved 15 screens)
│   ├── api/client.ts                  # Fetch wrapper + single-flight JWT refresh
│   ├── context/FlowguardContext.tsx   # Global state, auth, CRUD, polling, demo mode
│   ├── components/AppShell.tsx        # Sidebar, topbar, search Cmd+K, alerts, profile
│   ├── pages/*.tsx                    # 15 enterprise screens
│   ├── data/initialData.ts            # Offline Demo Mode dataset only
│   └── index.css                      # Tailwind v4 @theme tokens (--spacing-sp-*)
├── backend/
│   ├── pom.xml                        # Spring Boot 3.4.5, ByteBuddy JDK26 argLine
│   ├── Dockerfile                     # Multi-stage Maven build -> Eclipse Temurin 21 JRE
│   └── src/
│       ├── main/java/io/flowguard/    # Controllers, gateway, ratelimit, events, services, security
│       ├── main/resources/
│       │   ├── application.yml        # Postgres/Redis/Kafka config
│       │   ├── application-local.yml  # H2 PostgreSQL-mode local profile
│       │   ├── db/migration/          # V1__init_schema.sql, V2__seed_data.sql
│       │   └── lua/                   # token_bucket.lua, sliding_window.lua, fixed_window.lua, leaky_bucket.lua
│       └── test/java/io/flowguard/    # 4 unit & @SpringBootTest MockMvc suites (13 tests)
├── observability/                     # prometheus.yml & Grafana provisioning/dashboards
├── scripts/                           # showcase-demo.mjs, traffic-simulator.mjs, smoke-e2e.mjs
├── docker-compose.yml / nginx.conf / Dockerfile.frontend / .env.example
└── START_FLOWGUARD.bat / STOP_FLOWGUARD.bat / START_DOCKER.bat / RUN_TESTS.bat / RUN_DEMO.bat
```

---

## 6. Backend Package Structure (`backend/src/main/java/io/flowguard/`)
- `config/`: `FlowguardProperties`, `SecurityConfig`, `RedisConfig`, `KafkaConfig`, `DemoDataInitializer`
- `controller/`: `AuthController`, `PolicyController`, `UserController`, `ApiKeyController`, `TrafficController`, `AnalyticsController`, `ServiceHealthController`, `IntelligenceController`, `IncidentController`, `GeminiController`, `AuditLogController`, `SettingsController`
- `domain/entity/` (15 classes): `Role`, `SubscriptionPlan`, `AppUser`, `RefreshToken`, `RateLimitPolicy`, `ApiKey`, `RegisteredService`, `TrafficEventEntity`, `AnalyticsBucket`, `AnomalyRecord`, `Incident`, `IncidentTimelineEntry`, `AiRecommendation`, `AuditLog`, `WorkspaceSetting`
- `repository/` (13 JPA repositories)
- `dto/` (7 record-holder classes): `AuthDtos`, `PolicyDtos`, `UserPlanDtos`, `ApiKeyDtos`, `TrafficAnalyticsDtos`, `IntelligenceIncidentDtos`, `GeminiAuditSettingsDtos`
- `security/`: `JwtService`, `JwtAuthenticationFilter`, `CustomUserDetailsService`, `CorrelationIdFilter`, `CryptoHashUtil`, `ClientIpResolver`
- `ratelimit/`: `RateLimitDecision`, `RateLimiterStrategy`, `RedisRateLimiterEngine`, `DegradedLocalRateLimiter`, `DistributedRateLimiterService`
- `gateway/`: `GatewayRequestProcessor`, `GatewayDemoController`
- `events/`: `TrafficEventMessage`, `TrafficEventProducer`, `TrafficEventConsumer`, `TrafficEventProcessor`
- `service/`: `AuthService`, `PolicyService`, `UserService`, `ApiKeyService`, `AnalyticsService`, `AnomalyDetectionService`, `IncidentService`, `MicroserviceHealthService`, `GeminiAssistantService`, `AuditLogService`, `SettingsService`
- `exception/`: `ApiErrorResponse`, `GlobalExceptionHandler`, `ResourceNotFoundException`, `BusinessValidationException`, `UnauthorizedException`

---

## 7. Frontend Component & Page Structure (`src/`)
- Hash router in `src/App.tsx` renders `LoginPage` when unauthenticated or wraps 14 screens inside `AppShell.tsx`:
  `OverviewPage`, `ApiTrafficPage` (with 3 simulator presets & `SEED`/`SIM`/`LIVE` badges), `RateLimitingPage`, `CreatePolicyPage` (handles both create & edit via `editingPolicyId`), `MicroservicesPage`, `AiIntelligencePage`, `GeminiAssistantPage`, `IncidentsPage`, `IncidentDetailsPage`, `AnalyticsPage` (fetches `/api/v1/analytics/reports/export` CSV), `UsersPlansPage`, `ApiKeysPage`, `AuditLogsPage`, `SettingsPage`.
- **Preserve**: Do not replace Tailwind classes with plain CSS frameworks or alter the route names (`src/types/flowguard.ts`).

---

## 8. Database Schema, Tables & Relationships (`V1__init_schema.sql`)
13 tables using `BIGINT GENERATED BY DEFAULT AS IDENTITY` and `TIMESTAMP WITH TIME ZONE` (compatible with both PostgreSQL 16 and H2 PostgreSQL mode):
- `subscription_plans` (1:N -> `app_users.plan_id`)
- `app_users` (1:N -> `refresh_tokens.user_id`, 1:N -> `api_keys.owner_id` with `ON DELETE CASCADE`)
- `rate_limit_policies` (indexed on `(environment, status)` & `endpoint_pattern`)
- `registered_services`, `traffic_events` (unique `request_id`), `analytics_buckets` (unique `(bucket_start, granularity, environment, endpoint, plan_code)`)
- `anomaly_records`, `incidents` (`anomaly_id` FK), `incident_timeline_entries` (`incident_id` FK cascade), `ai_recommendations`, `audit_logs`, `workspace_settings`.

---

## 9. API Endpoints & Frontend Integrations
- Auth (`AuthController` <-> `authApi`): `POST /api/v1/auth/login`, `/register`, `/refresh`, `/logout`; `GET /me`, `/demo-config`.
- Policies (`PolicyController` <-> `policiesApi`): `GET /api/v1/policies`, `GET /{id}`, `POST` (ADMIN), `PUT /{id}` (ADMIN), `PATCH /{id}/toggle` (ADMIN), `DELETE /{id}` (ADMIN).
- Users & Plans (`UserController` <-> `usersApi`): `GET /api/v1/plans`, `GET/POST /api/v1/users` (POST ADMIN), `PATCH /users/{id}/status` (ADMIN), `PATCH /users/{id}/plan` (ADMIN).
- API Keys (`ApiKeyController` <-> `apiKeysApi`): `GET/POST /api/v1/api-keys`, `POST /{id}/rotate` (ADMIN), `POST /{id}/revoke` (ADMIN).
- Gateway & Traffic (`GatewayDemoController`, `TrafficController` <-> `trafficApi`): `GET/POST /gateway/v1/{payments,orders,products,auth/login,analytics,users}`, `GET /api/v1/traffic/logs`, `POST /api/v1/traffic/simulate`.
- Analytics (`AnalyticsController` <-> `analyticsApi`): `GET /api/v1/analytics/overview`, `/reports`, `/reports/export`.
- Health, Intelligence, Incidents, Gemini, Audit, Settings: `/api/v1/services`, `/services/failures`, `/system/status`, `/intelligence/{anomalies,risk-consumers,recommendations}`, `/recommendations/{id}/{approve,reject}` (ADMIN), `/incidents/**`, `/gemini/chat`, `/audit-logs` (ADMIN), `/settings` (PUT ADMIN).

---

## 10. Authentication & JWT Implementation
- `AuthService.login`: Verifies credentials via Spring's `AuthenticationManager` (`CustomUserDetailsService` + `BCryptPasswordEncoder(10)`). Issues HMAC-SHA256 JWT via `JwtService` (`accessTokenExpirationMs=900000`, claims `sub`, `uid`, `role`, `plan`) and opaque random refresh token hashed with `CryptoHashUtil.sha256Hex` in `refresh_tokens`.
- `JwtAuthenticationFilter`: Extracts `Bearer` JWT, validates signature/expiry, sets `SecurityContextHolder`.
- `AuthService.refresh`: Verifies `SHA-256(refreshToken)` is unrevoked & unexpired, revokes old token, returns new access + refresh tokens. Frontend `src/api/client.ts` deduplicates parallel `401` refreshes with `refreshPromise`.
- `ApiKeyService`: Keys use `fg_live_<prefix>_<random>`, stored only as SHA-256 `keyHash` + `maskedPrefix`. Raw secret returned once upon create/rotate.

---

## 11. Complete Gateway Request Lifecycle (`GatewayRequestProcessor.process`)
1. `CorrelationIdFilter` assigns/reads `X-Correlation-Id` into SLF4J `MDC`.
2. `resolveIdentity` checks `overrideApiKey`, `overrideUserCode` (simulator), `X-API-Key` header (SHA-256 lookup), `Bearer` JWT, or defaults to `anonymous/FREE`.
3. `DistributedRateLimiterService.checkRequest` filters non-paused policies by environment, endpoint match, plan scope, CIDR, and sorts by `specificityScore()`.
4. `RedisRateLimiterEngine` executes the selected Lua script (or falls back via `redis-failure-mode`).
5. Blocked requests return HTTP `429 Too Many Requests`, `Retry-After` (`>= 1s`), `X-RateLimit-*`, `X-Flowguard-Decision: BLOCKED`. Shadow policies allow while flagging `SHADOW_EXCEEDED`.
6. Allowed requests execute demo handler, measure `latencyMs` via `System.nanoTime()`, record Micrometer `Timer`, log sanitized metadata (no secrets), and emit `@Async TrafficEventMessage`.

---

## 12. Four Rate-Limiting Algorithms & Locations
Implemented in `backend/src/main/resources/lua/*.lua`, `RedisRateLimiterEngine.java`, and mirrored in `DegradedLocalRateLimiter.java`:
1. **Token Bucket** (`token_bucket.lua`): Hash `(tokens, lastRefillMs)`, refills continuously up to `maxRequests + burstCapacity` (`pol-1` on `/api/v1/payments`).
2. **Sliding Window Log** (`sliding_window.lua`): `ZSET` pruned via `ZREMRANGEBYSCORE`, unique member `{nowMs}-{requestId}` (`pol-2` on `/api/v1/auth/login`).
3. **Fixed Window Counter** (`fixed_window.lua`): `INCR` + conditional `EXPIRE` per time bucket (`pol-3` Global Quota).
4. **Leaky Bucket** (`leaky_bucket.lua`): Hash `(water, lastLeakMs)` draining at `maxRequests / windowMs` (`pol-4` on `/api/v1/analytics`).

---

## 13. Redis & Lua Implementation Details
`RedisConfig` loads 4 `DefaultRedisScript<List>` beans from `classpath:lua/*.lua`. `RedisRateLimiterEngine` invokes `stringRedisTemplate.execute(script, List.of(key), args...)`, receiving `[allowed, remaining, resetSec, retryAfterSec]`. If `DataAccessException` or `IllegalStateException` occurs, `DistributedRateLimiterService` applies `DEGRADED_LOCAL` (single-JVM fallback), `FAIL_OPEN`, or `FAIL_CLOSED`, exposing mode transparently via `X-Flowguard-Limiter-Mode`.

---

## 14. Kafka & Asynchronous Event Processing
`TrafficEventProducer.publish` is `@Async`. When `flowguard.kafka.enabled=true`, sends to topic `flowguard.traffic.events` keyed by `event.endpoint()`; on failure routes to `TrafficEventProcessor.processEvent`. When `flowguard.kafka.enabled=false` (`local`/`test`), invokes `TrafficEventProcessor` asynchronously in-process. `TrafficEventProcessor.processEvent` is `@Transactional` + `synchronized` (preventing concurrent `uq_analytics_bucket` races in async local mode) and deduplicates via `existsByRequestId`.

---

## 15. Anomaly Detection & Incident Management
`AnomalyDetectionService.evaluateAfterEvent` queries trailing 5-minute traffic per endpoint (`minSamples=10`). Computes `meanAndStdDev`, latency `zScore`, `blockedRatio` (`>= 0.25`), and `errorRatio` (`>= 0.15`). If exceeded (with a 2-minute per-endpoint cooldown), persists `AnomalyRecord` and, for `HIGH`/`CRITICAL`, calls `createIncidentFromAnomaly` (if no open incident exists on that endpoint). `IncidentService` manages timelines, remediation steps, resolution, and `AuditLog`.

---

## 16. Gemini AI Integration & Fallback
`GeminiAssistantService.chat` calls Gemini `generateContent` using server-only `GEMINI_API_KEY` (never exposed to browser) with 6 read-only `functionDeclarations` (`getTrafficMetrics`, `getUserRequestHistory`, `getRateLimitPolicy`, `getServiceHealth`, `getIncidentDetails`, `getAnomalyDetails`) for up to 3 tool-calling hops. If `GEMINI_API_KEY` is blank or unreachable, `synthesizeLocalGroundedResponse` queries live backend services and returns `geminiLive: false` transparently.

---

## 17. Docker & Infrastructure Configuration (8 GB RAM Optimized)
- [`docker-compose.yml`](docker-compose.yml) defines two profiles:
  - **CORE (default `docker compose up -d --build`, ~1.8 GB total limit)**: `postgres:16-alpine` (`mem_limit: 256m`, `shared_buffers=64MB`), `redis:7-alpine` (`mem_limit: 192m`, `--maxmemory 128mb`), `apache/kafka:3.8.0` KRaft (`mem_limit: 640m`, `KAFKA_HEAP_OPTS="-Xms256m -Xmx384m"`), `backend` (`mem_limit: 640m`, `JAVA_OPTS="-Xms128m -Xmx384m -XX:MaxMetaspaceSize=160m -XX:+UseSerialGC"`), `frontend` (`nginx:1.27-alpine`, `mem_limit: 96m`).
  - **FULL (`docker compose --profile full up -d --build`, ~2.3 GB total limit)**: Adds `prom/prometheus:v2.54.1` (`256m`, 2d retention) and `grafana/grafana:11.2.0` (`256m`, provisioned [`flowguard-dashboard.json`](observability/grafana/dashboards/flowguard-dashboard.json)).
- Persistent named volumes: `postgres_data`, `redis_data`, `kafka_data`, `prometheus_data`, `grafana_data`.

---

## 18. Local Mode vs. Full Infrastructure Mode
- **Local (`--spring.profiles.active=local` in `application-local.yml`)**: File H2 DB in PostgreSQL mode (`./data/flowguard-local`), `flowguard.kafka.enabled=false`, `flowguard.rate-limit.redis-failure-mode=DEGRADED_LOCAL`, `management.health.redis.enabled=false`. Surfaces `degraded_local` & `async-local-fallback` honestly in `/api/v1/system/status` and UI.
- **Full Mode (`application.yml` / Docker Compose)**: Real PostgreSQL 16, Redis 7 Lua execution, Apache Kafka broker, Prometheus, Grafana.

---

## 19. Exact Startup, Shutdown, Build & Test Commands
- **One-click Local Start**: `START_FLOWGUARD.bat` (auto-loads optional `GEMINI_API_KEY`/`GEMINI_MODEL` from `.env`, runs `java -Xms128m -Xmx384m -jar ... --spring.profiles.active=local` + `npm run dev`).
- **Stop Local**: `STOP_FLOWGUARD.bat` (kills `:8080` and `:5173`).
- **Docker CORE / FULL Start**: `START_DOCKER_CORE.bat` / `START_DOCKER_FULL.bat`.
- **Docker Stop (keeps data volumes)**: `STOP_DOCKER.bat`.
- **Health Check**: `CHECK_HEALTH.bat`.
- **Run All Tests & Builds**: `RUN_TESTS.bat` (`mvn -f backend/pom.xml test` **14/14**, `npm run lint`, `npm run build`).
- **Showcase Demo Script**: `RUN_DEMO.bat` -> `node scripts/showcase-demo.mjs http://localhost:8080`.
- **Portable E2E Smoke Script**: `node scripts/smoke-e2e.mjs`.

---

## 20. Demo Credentials (`DemoDataInitializer`)
- **ADMIN**: `alex.rivera@flowguard.io` / `FlowguardAdmin!2026` (`user_admin`, Enterprise)
- **USER**: `ops@fintech-alpha.io` / `FlowguardUser!2026` (`user_102`, Pro)
- Gated by `FLOWGUARD_DEMO_ENABLED=true` (set `false` in production).

---

## 21. Known Bugs & Unresolved Issues
1. **Docker / Postgres / Redis / Kafka runtime unverified locally**: Local Windows host lacks `docker`, `psql`, `redis-server`, and Kafka, so multi-container execution is verified by config/unit tests only, not live containers.
2. **Gemini Live HTTP Call**: Unverified at runtime without `GEMINI_API_KEY`; fallback verified live.
3. **Browser re-verification**: Verified live across `1920px`, `1440px`, `1024px`, and `390px` viewports with `0` console errors and `0` failed API calls (Login/Register card `448px` desktop / `358.4px` mobile, Overview `1184.8px`, Gemini bubble `318.1px`, Settings card `768px`). Followed by a final `min-w-[128px]` adjustment to `AppShell.tsx` Date Range `<select>` verified with `tsc --noEmit` and `vite build`.

---

## 22. Completed & Pending Tasks
- **Completed**: Backend API, Auth/JWT/RBAC, Flyway, 4 Redis Lua scripts, DegradedLocal fallback, 10-step Gateway, Kafka producer/consumer + idempotency, Z-score anomalies + incidents, Gemini function calling + fallback, Prometheus/Grafana/Docker configs, all 15 frontend screens, CSS root-cause fix, 13 backend tests, `tsc`, `vite build`, live JAR + Vite + `RUN_DEMO.bat`, 5 `.bat` scripts, full docs & handover ZIP.
- **Pending (External Host Required)**: Run `START_DOCKER.bat` on a Docker Desktop host to verify real PostgreSQL + Redis + Kafka + Grafana + Testcontainers; test live `GEMINI_API_KEY`.

---

## 23. Important Architectural Decisions & Reasons
1. **Modular monolith over microservices**: Transactional FK safety with clear extraction seams.
2. **Redis Lua over Java `HashMap`**: Prevents multi-instance limit multiplication and TOCTOU races.
3. **Server-side Gemini**: Keeps `GEMINI_API_KEY` off the client and enforces read-only tool calls + human approval before policy mutations.
4. **Statistical Z-score engine in Java**: Explainable, fast, zero external Python runtime required for core anomaly detection.

---

## 24. Actual Test Results & Unverified Functionality
- `mvn -f backend/pom.xml clean package`: **13 tests run, 0 failures, 0 errors, 0 skipped** (prior JAR build); `RUN_TESTS.bat` after adding `GeminiAssistantServiceTest`: **`14/14` backend pass**, `tsc --noEmit` **0 errors**, `vite build` **35 modules -> `dist/`**.
- Live `:8080` + `:5173` + `RUN_DEMO.bat`: Verified login, policy CRUD, API key, HTTP 200 vs HTTP 429 (`Retry-After`), suspicious auth spike, analytics totals, anomaly/incident counts, Gemini grounded fallback, and service health probes.

---

## 25. CSS Root-Cause Issue & Applied Fix
- **Root Cause**: `src/index.css` declared `--spacing-xs: 4px ... --spacing-3xl: 32px` inside Tailwind v4 `@theme`. In Tailwind CSS v4 (`4.3.5`), `--spacing-*` overrides `--container-*` for `max-w-*` utilities (`max-w-md` compiled to `var(--spacing-md)` = `12px`, `max-w-lg` = `16px`, `max-w-xl` = `20px`, `max-w-3xl` = `32px`), collapsing login/register cards, modals, settings cards, and chat bubbles. Even adding `--container-*` explicitly did not override `--spacing-*`.
- **Applied Fix**: Renamed custom spacing tokens in `src/index.css` to `--spacing-sp-xs` through `--spacing-sp-3xl` and updated all 16 `.tsx` files (`p-sp-*`, `gap-sp-*`, `px-sp-*`, etc.). Also fixed `AppShell.tsx` topbar overlap at `1024px`/`390px` and `ApiTrafficPage.tsx` `1024px` simulator grid. Compiled CSS now emits `--container-md: 28rem` and `.max-w-md { max-width: var(--container-md); }`.

---

## 26. Recommended Next Development Steps (Priority Order)
- `FLOWGUARD_FINAL_INTERVIEW_READY.zip`: Complete placement/interview handover (`INTERVIEW_READY.md`, `SECURITY_AUDIT.md`, `FINAL_QA_REPORT.md`, `DEPLOY_RENDER.md`, `render.yaml`, `Dockerfile.render`).
- Local security hardening (`SEC-01..04`) verified locally via `RUN_TESTS.bat`; awaiting user approval before `git push` to trigger Render redeploy.
