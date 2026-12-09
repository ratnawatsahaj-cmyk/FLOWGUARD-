# FLOWGUARD — Complete Project Mastery & Placement Study Guide

This guide teaches every core engineering concept inside **FLOWGUARD** using the exact classes, methods, and files implemented in this repository.

---

## 1. Java 21 Concepts Used in FLOWGUARD
- **Immutable `record` DTOs** (`backend/src/main/java/io/flowguard/dto/*.java`): `PolicyDto`, `AuthResponse`, `RateLimitDecision`, `TrafficEventMessage` replace verbose boilerplate POJOs with compact, immutable value types.
- **Pattern Matching `switch` Expressions** (`DistributedRateLimiterService.java:97`, `RedisRateLimiterEngine.java:47`, `PolicyService.java:135`): Exhaustive switch over enums (`Algorithm`, `ScopeType`, `RedisFailureMode`).
- **Concurrency Primitives**: `AtomicBoolean` (`lastRedisHealthy` in `DistributedRateLimiterService`, `kafkaHealthy` in `TrafficEventProducer`), `ConcurrentHashMap` (`endpointLatencies` in `AnomalyDetectionService`, per-key maps in `DegradedLocalRateLimiter`), and `synchronized` (`TrafficEventProcessor.processEvent`) prevent race conditions cleanly.

## 2. Spring Boot Fundamentals & Configuration
- **Entry Point**: [`FlowguardApplication.java`](backend/src/main/java/io/flowguard/FlowguardApplication.java) enables `@SpringBootApplication`, `@EnableAsync` (for non-blocking traffic event publishing), and `@EnableConfigurationProperties(FlowguardProperties.class)`.
- **Type-Safe Configuration**: [`FlowguardProperties.java`](backend/src/main/java/io/flowguard/config/FlowguardProperties.java) binds `flowguard.*` properties (`jwt`, `cors`, `demo`, `rateLimit`, `kafka`, `gemini`, `anomaly`).
- **Profiles**: Default `application.yml` targets Postgres/Redis/Kafka; `application-local.yml` activates H2 PostgreSQL mode + `DEGRADED_LOCAL` fallback.

## 3. Spring MVC, REST APIs & Dependency Injection
- Constructor injection is used consistently across all 12 controllers (`PolicyController`, `AuthController`, etc.) and services — zero `@Autowired` field injection, making unit testing with Mockito trivial (`RateLimiterEngineTest`).
- Standardized REST verbs: `GET`, `POST` (`201 Created`), `PUT`, `PATCH` (`/toggle`, `/status`, `/plan`), `DELETE` (`204 No Content`), plus `ResponseEntity<byte[]>` CSV download in `AnalyticsController.exportCsv`.

## 4. Spring Data JPA, Hibernate & SQL / Flyway
- **Schema Versioning**: [`V1__init_schema.sql`](backend/src/main/resources/db/migration/V1__init_schema.sql) and [`V2__seed_data.sql`](backend/src/main/resources/db/migration/V2__seed_data.sql) run on startup via Flyway while `spring.jpa.hibernate.ddl-auto=validate` guarantees entity-schema parity.
- **Query Methods & Aggregations**: `TrafficEventRepository` and `AnalyticsBucketRepository` combine derived Spring Data queries (`findByEnvironmentOrderByOccurredAtDesc`, `existsByRequestId`) with aggregate `@Query` metrics.

## 5. Spring Security, JWT & Cryptography
- [`SecurityConfig.java`](backend/src/main/java/io/flowguard/config/SecurityConfig.java): Configures stateless sessions (`SessionCreationPolicy.STATELESS`), CORS `exposedHeaders` (`Retry-After`, `X-RateLimit-*`), `BCryptPasswordEncoder(10)`, JSON `401`/`403` error responses, and `@EnableMethodSecurity`.
- [`JwtService.java`](backend/src/main/java/io/flowguard/security/JwtService.java) & [`JwtAuthenticationFilter.java`](backend/src/main/java/io/flowguard/security/JwtAuthenticationFilter.java): Validate `Authorization: Bearer` tokens without hitting the DB per request.
- [`CryptoHashUtil.java`](backend/src/main/java/io/flowguard/security/CryptoHashUtil.java): Hashes refresh tokens and `fg_live_` API keys with SHA-256 before persistence (`AuthService`, `ApiKeyService`).

## 6. Exception Handling & Validation
- [`GlobalExceptionHandler.java`](backend/src/main/java/io/flowguard/exception/GlobalExceptionHandler.java) (`@RestControllerAdvice`) normalizes `MethodArgumentNotValidException` (Jakarta Bean Validation `@NotBlank`, `@Min`, `@Max`, `@Email` in `PolicyDtos`, `AuthDtos`), `ResourceNotFoundException` (404), `UnauthorizedException` (401), and `AccessDeniedException` (403) into [`ApiErrorResponse`](backend/src/main/java/io/flowguard/exception/ApiErrorResponse.java) containing `MDC` `correlationId`.

## 7. Multithreading & Asynchronous Processing
- [`GatewayRequestProcessor.java`](backend/src/main/java/io/flowguard/gateway/GatewayRequestProcessor.java) never waits for DB telemetry writes; `@Async TrafficEventProducer.publish` executes on Spring's async executor.
- [`TrafficEventProcessor.java`](backend/src/main/java/io/flowguard/events/TrafficEventProcessor.java) uses `synchronized` + `existsByRequestId` idempotency so concurrent `@Async` tasks safely upsert `AnalyticsBucket` rows without unique-constraint crashes.

## 8. Redis, Distributed Systems & Rate-Limiting Algorithms
- [`RedisConfig.java`](backend/src/main/java/io/flowguard/config/RedisConfig.java) registers 4 Lua scripts (`token_bucket.lua`, `sliding_window.lua`, `fixed_window.lua`, `leaky_bucket.lua`) executed atomically by [`RedisRateLimiterEngine.java`](backend/src/main/java/io/flowguard/ratelimit/RedisRateLimiterEngine.java) to prevent multi-node race conditions.
- [`DistributedRateLimiterService.java`](backend/src/main/java/io/flowguard/ratelimit/DistributedRateLimiterService.java) implements specificity scoring (`specificityScore`), scope keys (`IP`, `USER`, `PLAN`, `ENDPOINT`), `SHADOW` dry-run mode, and `DEGRADED_LOCAL` / `FAIL_OPEN` / `FAIL_CLOSED` failure modes.

## 9. Kafka & Event-Driven Architecture
- [`TrafficEventProducer.java`](backend/src/main/java/io/flowguard/events/TrafficEventProducer.java) partitions `flowguard.traffic.events` by `event.endpoint()`. [`TrafficEventConsumer.java`](backend/src/main/java/io/flowguard/events/TrafficEventConsumer.java) listens with `@KafkaListener` and delegates to `TrafficEventProcessor`.

## 10. Anomaly Detection, Observability & AI Integration
- [`AnomalyDetectionService.java`](backend/src/main/java/io/flowguard/service/AnomalyDetectionService.java): Statistical rolling `meanAndStdDev`, Z-score spike detection (`>= 2.2`), blocked ratio (`>= 25%`), auto-incident creation, and admin approval gating (`approveRecommendation`).
- Observability: [`CorrelationIdFilter.java`](backend/src/main/java/io/flowguard/security/CorrelationIdFilter.java) (`MDC`), Micrometer counters/timers scraped at `/actuator/prometheus`, provisioned Grafana dashboard [`flowguard-dashboard.json`](observability/grafana/dashboards/flowguard-dashboard.json).
- [`GeminiAssistantService.java`](backend/src/main/java/io/flowguard/service/GeminiAssistantService.java): Multi-turn `functionDeclarations` + `functionResponse` tool loop over 6 backend telemetry methods, with grounded fallback when `GEMINI_API_KEY` is absent.

## 11. React, TypeScript & CSS Architecture
- [`src/api/client.ts`](src/api/client.ts): Typed `fetch` wrapper with single-flight `refreshPromise` preventing parallel `401` refresh race conditions.
- [`src/context/FlowguardContext.tsx`](src/context/FlowguardContext.tsx): Global state, hash routing, RBAC-aware data loading, periodic polling.
- [`src/index.css`](src/index.css): Tailwind v4 `@theme` design tokens using `--spacing-sp-*` so `max-w-*` containers keep native `28rem`–`48rem` widths.

## 12. Testing & Debugging Exercises
- **Inspect Tests**: [`RateLimiterEngineTest.java`](backend/src/test/java/io/flowguard/ratelimit/RateLimiterEngineTest.java), [`AuthAndSecurityIntegrationTest.java`](backend/src/test/java/io/flowguard/security/AuthAndSecurityIntegrationTest.java), [`PolicyApiKeyAndGatewayIntegrationTest.java`](backend/src/test/java/io/flowguard/gateway/PolicyApiKeyAndGatewayIntegrationTest.java), [`AnalyticsAnomalyIncidentGeminiTest.java`](backend/src/test/java/io/flowguard/intelligence/AnalyticsAnomalyIncidentGeminiTest.java).
- **Hands-On Exercise 1**: Trace `GatewayRequestProcessor.process` line by line while running `node scripts/traffic-simulator.mjs http://localhost:8080 /gateway/v1/auth/login 25 user_412`.
- **Hands-On Exercise 2**: Add a new read-only diagnostic tool (`getTopBlockedEndpoints`) in `GeminiAssistantService.buildToolDeclarations()` + `invokeBackendTool()`.
- **Hands-On Exercise 3**: Inspect `src/index.css` and verify in `dist/assets/*.css` why `--spacing-md` collides with `max-w-md` in Tailwind CSS v4 while `--spacing-sp-md` does not.
