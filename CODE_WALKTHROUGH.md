# FLOWGUARD — Package-by-Package Code Walkthrough

## 1. Backend (`backend/src/main/java/io/flowguard/`)

### `config/`
- [`FlowguardProperties.java`](backend/src/main/java/io/flowguard/config/FlowguardProperties.java): Strongly typed `@ConfigurationProperties(prefix = "flowguard")` binding JWT durations/secrets, CORS origins, demo accounts, Redis failure mode (`FAIL_OPEN`, `FAIL_CLOSED`, `DEGRADED_LOCAL`), Kafka toggle/topic, Gemini model/key, and anomaly thresholds.
- [`SecurityConfig.java`](backend/src/main/java/io/flowguard/config/SecurityConfig.java): Configures stateless JWT security, CORS (`exposedHeaders` includes `Retry-After` and `X-RateLimit-*` so browsers can read rate-limit headers), BCrypt (`strength=10`), JSON 401/403 handlers (`ApiErrorResponse`), and open routes (`/api/v1/auth/*`, `/gateway/**`, `/actuator/health`, `/actuator/prometheus`).
- [`RedisConfig.java`](backend/src/main/java/io/flowguard/config/RedisConfig.java): Loads the four Lua scripts from `classpath:lua/*.lua` into singleton `DefaultRedisScript<List>` beans so Redis caches SHA-1 digests cleanly via `EVALSHA`.
- [`DemoDataInitializer.java`](backend/src/main/java/io/flowguard/config/DemoDataInitializer.java): When `flowguard.demo.enabled=true`, seeds demo `ADMIN` (`alex.rivera@flowguard.io`) and `USER` (`ops@fintech-alpha.io`) accounts, sample `api_keys` (SHA-256 hashed), initial `traffic_events` + `analytics_buckets`, and seed audit logs.

### `security/`
- [`CorrelationIdFilter.java`](backend/src/main/java/io/flowguard/security/CorrelationIdFilter.java): High-precedence servlet filter attaching `X-Correlation-Id` to response headers and SLF4J `MDC`.
- [`JwtService.java`](backend/src/main/java/io/flowguard/security/JwtService.java): Generates & validates HMAC-SHA256 JWTs with `sub`, `uid`, `role`, `plan`.
- [`JwtAuthenticationFilter.java`](backend/src/main/java/io/flowguard/security/JwtAuthenticationFilter.java): Populates `SecurityContextHolder` from valid `Bearer` JWTs.
- [`CryptoHashUtil.java`](backend/src/main/java/io/flowguard/security/CryptoHashUtil.java): SHA-256 hex digest utility for refresh tokens and API keys (`api_keys.key_hash`, `refresh_tokens.token_hash`).

### `ratelimit/` & `gateway/`
- [`RedisRateLimiterEngine.java`](backend/src/main/java/io/flowguard/ratelimit/RedisRateLimiterEngine.java): Executes `token_bucket.lua`, `sliding_window.lua`, `fixed_window.lua`, or `leaky_bucket.lua` atomically against Redis and builds `RateLimitDecision`.
- [`DegradedLocalRateLimiter.java`](backend/src/main/java/io/flowguard/ratelimit/DegradedLocalRateLimiter.java): Explicit single-node fallback implementing all four algorithms with synchronized per-key state, stamping `X-Flowguard-Limiter-Mode: degraded-local-fallback`.
- [`DistributedRateLimiterService.java`](backend/src/main/java/io/flowguard/ratelimit/DistributedRateLimiterService.java): Selects the highest-specificity non-paused policy matching environment, endpoint, plan, and CIDR; computes identity scope (`IP`, `USER`, `PLAN`, `ENDPOINT`); delegates to `RedisRateLimiterEngine` and handles `DataAccessException` according to `redis-failure-mode`; increments Micrometer decision/error counters.
- [`GatewayRequestProcessor.java`](backend/src/main/java/io/flowguard/gateway/GatewayRequestProcessor.java): Implements the 10-step gateway pipeline for `/gateway/v1/*` and `/api/v1/traffic/simulate`, setting RFC/industry headers (`Retry-After`, `X-RateLimit-*`, `X-Flowguard-Decision`) and emitting `@Async` traffic events.

### `events/` & `service/`
- [`TrafficEventProducer.java`](backend/src/main/java/io/flowguard/events/TrafficEventProducer.java) & [`TrafficEventConsumer.java`](backend/src/main/java/io/flowguard/events/TrafficEventConsumer.java): Publish/consume `TrafficEventMessage` on `flowguard.traffic.events`, falling back asynchronously to `TrafficEventProcessor` if Kafka is disabled or unreachable.
- [`TrafficEventProcessor.java`](backend/src/main/java/io/flowguard/events/TrafficEventProcessor.java): Deduplicates via `existsByRequestId`, persists `TrafficEventEntity`, atomically updates minute `AnalyticsBucket` rows, updates `usage24h`/`blocked24h` counters, and invokes `AnomalyDetectionService`.
- [`AnomalyDetectionService.java`](backend/src/main/java/io/flowguard/service/AnomalyDetectionService.java): Computes rolling sample mean, standard deviation, and Z-score; triggers `AnomalyRecord` and auto-creates `Incident` + `IncidentTimelineEntry` for `HIGH`/`CRITICAL` anomalies; handles admin recommendation approvals (`pol-*` mutation + audit trail).
- [`GeminiAssistantService.java`](backend/src/main/java/io/flowguard/service/GeminiAssistantService.java): Calls Gemini `generateContent` with 6 function declarations (`getTrafficMetrics`, `getUserRequestHistory`, `getRateLimitPolicy`, `getServiceHealth`, `getIncidentDetails`, `getAnomalyDetails`), executes up to 3 tool-calling hops, parses structured JSON, and degrades gracefully to telemetry-grounded synthesis when offline or unconfigured.

## 2. Frontend (`src/`)

- [`src/api/client.ts`](src/api/client.ts): Centralized `fetch` wrapper injecting `Authorization: Bearer`, performing single-flight `/api/v1/auth/refresh` on HTTP `401`, and throwing typed `ApiError` with backend `correlationId`.
- [`src/context/FlowguardContext.tsx`](src/context/FlowguardContext.tsx): Holds authenticated user, live data slices, environment (`Production`/`Staging`/`Sandbox`) & timeRange selectors, real backend CRUD actions, stream pause/resume polling, and explicit **Offline Demo Mode** preview toggle on Login.
- [`src/components/AppShell.tsx`](src/components/AppShell.tsx): Preserves the sidebar, search filter, system health/limiter mode banner, and top bar across all 14 authenticated pages.
