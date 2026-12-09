# FLOWGUARD — Placement & Interview Mastery Guide (`INTERVIEW_READY.md`)

**Live Cloud URL:** `https://flowguard-jout.onrender.com/`  
**Repository:** `https://github.com/ratnawatsahaj-cmyk/FLOWGUARD-`  
**Architecture Style:** Production-hardened **Modular Monolith** (`io.flowguard`) with Redis Lua distributed state, Kafka async event pipeline, and unified single-container Render deployment (`Dockerfile.render`).

---

## 1. Architecture & Technology Stack
- **Frontend:** React 19, TypeScript, Vite 8, Tailwind CSS v4, `lucide-react`, centralized typed client (`src/api/client.ts` with single-flight JWT refresh), global state (`src/context/FlowguardContext.tsx`), 15 operational SaaS screens (`src/pages/*.tsx`).
- **Backend:** Java 21 (`--release 21`), Spring Boot 3.4.5, Spring Security (`BCryptPasswordEncoder(10)` + HMAC-SHA256 JWT + rotating SHA-256 refresh tokens), Spring Data JPA / Hibernate (`ddl-auto: validate`), Flyway (`V1__init_schema.sql`, `V2__seed_data.sql`), Jakarta Bean Validation, Micrometer + Prometheus Actuator.
- **Distributed Infrastructure:**
  - **PostgreSQL 16**: Source of truth for users, plans, policies, hashed API keys, traffic events, analytics buckets, anomalies, incidents, and audit logs. (`RenderUrlEnvironmentPostProcessor` parses Render `DATABASE_URL` dynamically.)
  - **Redis 7 / Valkey**: Single shared distributed rate-limiting state across instances via atomic Lua scripts (`RedisRateLimiterEngine`). Supports `DEGRADED_LOCAL`, `FAIL_OPEN`, and `FAIL_CLOSED`.
  - **Apache Kafka 3.8 (KRaft)**: Used in local Docker (`kafka-streaming`, topic `flowguard.traffic.events` + `.dlt`); cloud `$0` Render uses `FLOWGUARD_KAFKA_ENABLED=false` (`async-local-fallback`).
  - **Google Gemini (`gemini-3.5-flash-lite`)**: Server-side `RestClient` multi-turn function calling (`GeminiAssistantService`) with 6 read-only telemetry tools and deterministic grounded fallback.
- **Why Modular Monolith (Not Premature Microservices):** Strict package isolation (`gateway/`, `ratelimit/`, `events/`, `service/`) preserves ACID foreign keys across policies, incidents, and audit logs while allowing zero-rewrite extraction of the gateway or consumer into separate deployments later.

---

## 2. 10-Step API Gateway Request Lifecycle (`GatewayRequestProcessor.java`)
1. `CorrelationIdFilter` attaches/propagates `X-Correlation-Id` into SLF4J `MDC`.
2. Identity resolution inspects `X-API-Key` (SHA-256 lookup against `api_keys.key_hash`), `Bearer` JWT (`JwtService`), or falls back to `anonymous / FREE`.
3. `DistributedRateLimiterService.checkRequest` fetches active policies for the environment, filters by endpoint/IP CIDR/plan, and ranks by `specificityScore()`.
4. `RedisRateLimiterEngine.evaluate` invokes the matched atomic Lua script in Redis 7 (`fg:rl:{algo}:{policy}:{identity}`).
5. If exceeded: returns **HTTP `429 Too Many Requests`** + `Retry-After` + `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`, `X-Flowguard-Decision: BLOCKED`, `X-Flowguard-Limiter-Mode`.
6. If allowed: forwards to downstream handler (`ALLOWED` / `SHADOW_EXCEEDED`).
7. Measures latency with `System.nanoTime()`.
8. Records `flowguard.gateway.request.latency` Micrometer timer and decision counters.
9. Emits `@Async TrafficEventMessage` (`TrafficEventProducer`) to Kafka or `async-local-fallback`, updating minute `analytics_buckets` idempotently (`existsByRequestId`) and running Z-score `AnomalyDetectionService` (auto-opening `Incident` on `HIGH`/`CRITICAL`).
10. Returns response with correlation & rate-limit headers (never logs raw JWTs or API keys).

---

## 3. Four Rate-Limiting Algorithms (`backend/src/main/resources/lua/`)
1. **Token Bucket (`token_bucket.lua`)**: Stores hash `{tokens, lastRefillMs}`; refills linearly at `maxRequests / windowMs` up to `maxRequests + burstCapacity`. Best for APIs needing smooth bursts (e.g., `/api/v1/payments`).
2. **Sliding Window Log (`sliding_window.lua`)**: Redis `ZSET` keyed by `{nowMs}-{requestId}`; executes `ZREMRANGEBYSCORE` to evict expired entries and counts remaining members atomically. Eliminates fixed-window boundary double-bursts; ideal for `/api/v1/auth/login`.
3. **Fixed Window Counter (`fixed_window.lua`)**: `INCR` + `EXPIRE` on epoch bucket key `fg:rl:fw:{policy}:{identity}:{bucket}`. Fastest, O(1) memory (`O(1)` vs `O(N)` log), tiny boundary spike risk.
4. **Leaky Bucket (`leaky_bucket.lua`)**: Models water level `{water, lastLeakMs}` draining at constant rate `maxRequests / windowMs`. Smooths heavy export traffic (`/api/v1/analytics`) to protect downstream pools.

---

## 4. Key Source-Code Walkthrough
- `RenderUrlEnvironmentPostProcessor.java`: `EnvironmentPostProcessor` converting Render `DATABASE_URL` (`postgres://...`) and `REDIS_URL` (`redis[s]://...`) into Spring Boot properties at startup.
- `SecurityConfig.java`: Stateless `SecurityFilterChain`, `@EnableMethodSecurity`, wildcard CORS (`setAllowedOriginPatterns`), public SPA static + `/actuator/health`, `ADMIN`-restricted `/actuator/prometheus` in `production`.
- `JwtService.java`: HMAC-SHA256 signing/parsing; rejects default dev secret in `production` profile.
- `ApiKeyService.java`: Generates `fg_live_*` tokens, stores only SHA-256 hex digest, enforces ownership/ADMIN check (`resolveOwner`, `listForActor`).
- `AnomalyDetectionService.java`: Computes rolling 5-minute `meanAndStdDev`, latency Z-score (`>= 2.2`), blocked ratio (`>= 0.25`), and 5xx error ratio (`>= 0.15`), auto-creating incidents with 2-minute cooldown.
- `GeminiAssistantService.java`: Up to 4-hop REST loop calling Gemini `generateContent` with `functionDeclarations`; final hop enforces `responseMimeType: application/json`; falls back cleanly when API key is missing/unreachable.

---

## 5. Top 50 Interview Questions & Answers

### Java, OOP & Concurrency
1. **Why use Java `record` types for DTOs?** Immutable value carriers, compact constructors, structural `equals`/`hashCode`, and clean Jackson serialization (`AuthDtos.java`, `TrafficAnalyticsDtos.java`).
2. **How does `GatewayRequestProcessor` prevent thread blocking on analytics writes?** It marks `TrafficEventProducer.publish` `@Async`, decoupling request latency from PostgreSQL persistence.
3. **Why is `TrafficEventProcessor.processEvent` `synchronized` + `@Transactional`?** In local/async fallback mode without Kafka partitions, concurrent `@Async` threads rolling up the same minute bucket would trigger unique constraint races (`uq_analytics_bucket`).
4. **Why `AtomicBoolean` in `TrafficEventProducer` and `DistributedRateLimiterService`?** Thread-safe lock-free visibility across Tomcat worker threads for reporting live Redis/Kafka health without mutex contention.
5. **Why `System.nanoTime()` instead of `System.currentTimeMillis()` for latency?** `nanoTime()` is monotonic and unaffected by NTP wall-clock jumps.
6. **How is SHA-256 hashing implemented for API keys and refresh tokens?** Via `MessageDigest.getInstance("SHA-256")` in `CryptoHashUtil.sha256Hex` (hex-encoded deterministic lookup vs slow BCrypt for passwords).
7. **Why BCrypt for user passwords but SHA-256 for API keys?** Passwords are low-entropy and user-chosen (require salted slow stretching `BCryptPasswordEncoder(10)`); `fg_live_` keys have 28 random chars (high entropy, need O(1) indexed DB lookup).
8. **How are enums mapped safely in JPA entities?** `@Enumerated(EnumType.STRING)` so enum reordering in Java never corrupts integer columns in PostgreSQL.

### Spring Boot, JPA & Flyway
9. **Why `ddl-auto: validate` alongside Flyway?** Guarantees Hibernate entities match the Flyway-migrated PostgreSQL schema cleanly and fails fast on drift.
10. **What does `spring.jpa.open-in-view=false` prevent?** Prevents database connections from staying checked out of HikariCP during JSON serialization/HTTP rendering, eliminating connection-pool starvation under concurrency.
11. **How does `RenderUrlEnvironmentPostProcessor` run before Spring creates the DataSource?** `EnvironmentPostProcessor` hooks into `SpringApplication` before bean factory creation via `META-INF/spring.factories`.
12. **Why cap HikariCP (`maximum-pool-size: 5`) in `application-production.yml`?** Free/starter managed Postgres instances enforce strict connection limits; small pools prevent connection exhaustion across deploys.
13. **How are exceptions standardized?** `GlobalExceptionHandler` (`@RestControllerAdvice`) returns `ApiErrorResponse` with timestamp, status, message, path, `correlationId` (`MDC`), and Bean Validation `fieldErrors`.
14. **How does Spring Boot serve React in `Dockerfile.render`?** Stage 1 runs `vite build`, Stage 2 copies `dist/` into `src/main/resources/static/` so Tomcat serves static SPA files and `/api/**` from one container on `$PORT`.
15. **What is graceful shutdown in `application-production.yml`?** `server.shutdown: graceful` waits up to `20s` for in-flight HTTP requests to finish before stopping Tomcat during Render deployments.

### Security & Authentication (OWASP)
16. **Explain FLOWGUARD's access + refresh token flow.** Short-lived stateless JWT access token (15m) + stateful opaque `fgr_*` refresh token (14d) hashed in `refresh_tokens`; `/refresh` revokes the old token (rotation) and issues a new pair.
17. **What happens if a rotated refresh token is replayed?** Lookup finds `revoked = true`, throws `401 Unauthorized` (`Refresh token has expired or been revoked`).
18. **How does `client.ts` prevent parallel 401 refresh storms?** A module-level `refreshPromise` deduplicates simultaneous `401` responses into one `/auth/refresh` call.
19. **What IDOR bug was found and fixed in `ApiKeyService`?** `resolveOwner` previously trusted `req.userId()` for any user; fixed to throw `AccessDeniedException` (`403`) unless caller has `Role.ADMIN`, and `listForActor` filters non-admin keys by owner email.
20. **How was mass assignment / tier escalation fixed in `/auth/register`?** `AuthService.register` clamps `"ENTERPRISE"` requests down to `"FREE"` so public users cannot self-grant Enterprise quotas.
21. **Why restrict `/api/v1/traffic/simulate` to `ADMIN`?** Prevents normal users from forging bursts impersonating `user_admin` or exhausting backend quotas.
22. **How does `JwtService` protect production secrets?** Rejects startup if `production` profile uses the default dev JWT secret or any secret < 32 bytes.
23. **How is CORS secured?** `SecurityConfig` uses `setAllowedOriginPatterns` from `CORS_ALLOWED_ORIGINS`; untrusted origins return `403`.
24. **Why is `/actuator/prometheus` `ADMIN`-only in production?** Exposing JVM/route metrics publicly can leak internal topology; in Docker Compose, internal Prometheus scrapes it with `FLOWGUARD_PUBLIC_PROMETHEUS=true`.
25. **How do you mitigate Gemini prompt injection and accidental policy deletion?** Only 6 read-only telemetry tools are exposed to Gemini (`GeminiAssistantService`), input is bounded (`@Size(max=2000)`), and recommendations require explicit `ADMIN` POST approval.

### Redis, Rate Limiting & Distributed Systems
26. **Why use Redis Lua scripts instead of Java `HashMap` or `GET` + `SET` in Redis?** Java `HashMap` fails across multiple instances (`N * limit`); separate `GET` + `SET` causes TOCTOU race conditions under concurrency. Redis executes Lua atomically on a single thread.
27. **Compare Token Bucket vs Sliding Window Log.** Token Bucket uses O(1) Redis memory (2 fields) and allows controlled bursts; Sliding Window Log (`ZSET`) gives exact rolling enforcement without boundary spikes at O(N) memory per active key.
28. **Compare Fixed Window vs Leaky Bucket.** Fixed Window is simplest O(1) counter per time bucket; Leaky Bucket shapes output rate smoothly at `maxRequests / windowMs`.
29. **What is the thundering-herd boundary problem in Fixed Window?** A user sending 100% of quota at `00:59` and 100% at `01:01` achieves 2x limit across 2 seconds.
30. **Explain FLOWGUARD's 3 Redis failure modes.** `DEGRADED_LOCAL` (per-JVM fallback + `X-Flowguard-Limiter-Mode: degraded-local-fallback`), `FAIL_OPEN` (allow traffic if Redis dies to preserve availability), `FAIL_CLOSED` (reject traffic for strict security endpoints).
31. **How does specificity ranking work when multiple policies match?** `DistributedRateLimiterService.specificityScore` scores exact endpoint > wildcard, explicit CIDR > `0.0.0.0/0`, specific plan > `All Plans`, ensuring specific shields beat global defaults.
32. **What headers must an HTTP 429 API return?** HTTP `429 Too Many Requests`, `Retry-After` (seconds >= 1), `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`.
33. **How did you prove distributed multi-instance rate limiting?** `RateLimiterEngineTest` tests two `RedisRateLimiterEngine` instances sharing one Redis store enforcing a single shared limit of 3, and live Docker/Render verified `fg:rl:*` keys.

### Kafka, Analytics, Anomalies & Gemini AI
34. **Why partition `flowguard.traffic.events` by `endpoint`?** Preserves per-endpoint event ordering within Kafka partitions across consumers.
35. **How is idempotency guaranteed in Kafka consumers (`at-least-once` delivery)?** `TrafficEventProcessor` checks `existsByRequestId(event.requestId())` backed by a `UNIQUE` DB constraint on `traffic_events.request_id`.
36. **What happens if a Kafka message repeatedly fails processing?** `KafkaConfig` configures `DefaultErrorHandler` with 2 retries (`1000ms` backoff) and `DeadLetterPublishingRecoverer` routing to `flowguard.traffic.events.dlt`.
37. **How does `AnomalyDetectionService` detect anomalies without an ML model?** Computes trailing 5-minute baseline mean & sample standard deviation, flagging latency Z-score `>= 2.2`, blocked ratio `>= 25%`, or 5xx error ratio `>= 15%`.
38. **Why honest distinction between statistical anomaly detection and ML?** Avoids overclaiming; Z-score + threshold ratios are deterministic, explainable, fast (`<5ms`), and require zero training dataset.
39. **How does Gemini function calling work in `GeminiAssistantService`?** Sends user prompt + 6 tool schemas -> Gemini returns `functionCall` -> backend executes internal Java services -> returns `functionResponse` -> repeats up to 4 hops -> final JSON response.
40. **Why force `responseMimeType: application/json` ONLY on the last hop or final text turn?** Combined with `tools` on hop 0–2, Gemini can choose functions; omitting `tools` on `hop == 3` prevents infinite tool-call loops.
41. **What happens if `GEMINI_API_KEY` expires or hits rate limits?** Catches exception cleanly and calls `synthesizeLocalGroundedResponse`, returning real DB metrics with `geminiLive: false`.

### Cloud Deployment, Docker & Observability
42. **Why did Tailwind CSS v4 collapse `max-w-md` cards originally?** Custom `--spacing-md: 12px` inside `@theme` collided with Tailwind v4 container sizing (`--spacing-*` overrides `--container-*`). Renamed to `--spacing-sp-*`.
43. **Why did Nginx Alpine fail Docker healthcheck with `localhost:80`?** BusyBox `wget` resolves `localhost` to IPv6 `[::1]`, whereas `nginx.conf` bound IPv4 `listen 80;`. Switched healthcheck to `127.0.0.1:80`.
44. **How did you fit 5 containers (Postgres, Redis, Kafka, Spring Boot, Nginx) inside an 8 GB RAM Windows laptop?** `.wslconfig` (`memory=3GB`), `mem_limit` caps in `docker-compose.yml`, SerialGC (`-Xmx384m` backend, `-Xmx384m` Kafka), totaling ~`890 MiB` active RAM.
45. **Why merge frontend + backend into `Dockerfile.render` for Render Free Tier?** Render grants 750 free hours/month across services; 1 container avoids double cold starts, avoids split-origin CORS/proxy overhead, and fits `-Xmx280m` in 512 MB.
46. **What are the Render Free Tier trade-offs to mention in interviews?** 15-minute idle spin-down (20–50s cold start), 30-day Postgres expiration, 25 MB ephemeral Redis, and Kafka disabled (`async-local-fallback`).
47. **How is observability wired without external SaaS?** `CorrelationIdFilter` (`MDC`), `/actuator/health` liveness/readiness probes, Micrometer timers/counters exported to `/actuator/prometheus`, plus pre-provisioned Grafana dashboard.
48. **What happens during a cold-start schema update?** Flyway checks `flyway_schema_history` inside PostgreSQL and runs only pending versioned SQL migrations cleanly inside a transaction.
49. **How would you scale FLOWGUARD to 100k RPS in production?** Extract `gateway/` + `ratelimit/` behind an Envoy/Spring Cloud Gateway tier, shard Redis Cluster by `{policy}:{identity}` hash tag, use ClickHouse/TimescaleDB for `traffic_events`, and stream via multi-broker Kafka.
50. **Why did you enforce `FLOWGUARD_DEMO_ENABLED=false` in `application-production.yml`?** Prevents attackers from logging into seeded predictable credentials (`alex.rivera@flowguard.io`) on a public internet deployment.

---

## 6. 5-Minute Live Demo Script
1. **Open Live URL (`https://flowguard-jout.onrender.com/`)**: Show responsive dark SaaS Login/Register UI, explain JWT + Redis `production` mode (`status` pill shows `redis-distributed`).
2. **Sign In & Overview**: Show KPI cards, 2xx/4xx/5xx distribution, and real telemetry charts.
3. **Rate Limiting & 429 Enforcement**: Show `/gateway/v1/auth/login` Sliding Window (`20 req/min`) tripping real **HTTP 429 + `Retry-After`** via Redis Key Value Lua script.
4. **Analytics & Incidents**: Refresh Traffic Logs / Analytics to show the live persisted `200` and `429` requests in PostgreSQL + anomaly/incident tracking.
5. **Gemini Operational Copilot**: Ask *"Why are requests being blocked and which endpoint has active incidents?"* -> point out **live function calling** (`getTrafficMetrics`, `getIncidentDetails`, `getAnomalyDetails`) and human-in-the-loop **Approve Change** button.

---

## 7. Placement Resume Bullets
- **Engineered FLOWGUARD**, a full-stack distributed API rate-limiting & observability platform (**Java 21, Spring Boot 3.4, React 19, TypeScript, PostgreSQL 16, Redis 7, Apache Kafka**), enforcing atomic **Token Bucket, Sliding Window Log, Fixed Window, and Leaky Bucket** policies via Redis Lua scripts with sub-millisecond evaluation and HTTP `429 Retry-After` enforcement.
- **Built an event-driven traffic analytics & statistical anomaly pipeline** using Kafka (KRaft) + idempotent PostgreSQL minute rollups, detecting latency Z-score spikes (`z >= 2.2`) and blocked-ratio bursts with automated incident creation.
- **Integrated Google Gemini 3.5 Flash Lite multi-turn function calling** grounded in 6 read-only backend telemetry tools, paired with JWT refresh-token rotation, RBAC (`ADMIN`/`USER`), SHA-256 API keys, OWASP hardening, Docker Compose, and cloud deployment on Render.
