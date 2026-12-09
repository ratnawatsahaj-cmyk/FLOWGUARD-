# FLOWGUARD — AI-Powered Distributed Rate Limiting & Intelligent API Traffic Management Platform

FLOWGUARD is a full-stack enterprise API traffic management platform featuring a **React + TypeScript + Vite + Tailwind CSS v4** operational control plane backed by a **Spring Boot 3.4.5 (Java 21 target / JDK 26 tested)** control plane and API gateway, **PostgreSQL 16 + Flyway** persistence, **Redis 7 Lua-atomic distributed rate limiting**, **Apache Kafka (KRaft)** event-driven analytics, **statistical anomaly detection + incident automation**, **Google Gemini operational copilot with function calling**, and **Prometheus + Grafana** observability.

---

## Key Features

- **15 Operational UI Screens Preserved**: Login, Overview Dashboard, API Traffic, Rate Limiting, Create/Edit Policy, Microservices Observability, AI Intelligence, Gemini Assistant, Incident Management, Incident Details, Analytics, Users & Plans, API Keys, Audit Logs, and Settings.
- **Distributed Redis Rate-Limiting Engine (Atomic Lua)**:
  - **Token Bucket** (`token_bucket.lua`) — burst tolerance + continuous refill
  - **Sliding Window Log** (`sliding_window.lua`) — Redis `ZSET` exact rolling window
  - **Fixed Window Counter** (`fixed_window.lua`) — atomic `INCR` + `EXPIRE`
  - **Leaky Bucket** (`leaky_bucket.lua`) — queue smoothing with constant leak rate
  - **Shared Multi-Instance State**: Multiple backend nodes read/write atomic Lua state in Redis, returning HTTP `429 Too Many Requests`, `Retry-After`, `X-RateLimit-Limit`, `X-RateLimit-Remaining`, `X-RateLimit-Reset`, `X-Flowguard-Decision`, and `X-Flowguard-Limiter-Mode`.
  - **Explicit Redis Failure Modes**: Configurable `DEGRADED_LOCAL` (explicitly flagged via `X-Flowguard-Limiter-Mode: degraded-local-fallback`), `FAIL_OPEN`, or `FAIL_CLOSED`.
- **10-Step API Gateway Request Lifecycle** (`/gateway/v1/*`): Correlation IDs (`X-Correlation-Id`), API Key (`X-API-Key` SHA-256 hash lookup) & JWT validation, specificity-ranked policy matching, distributed rate limiting, latency measurement, structured logging (no raw secrets logged), and asynchronous event publishing.
- **Spring Security + JWT Authentication & RBAC**:
  - BCrypt password hashing (`strength = 10`)
  - Stateless JWT access tokens + rotating SHA-256 hashed refresh tokens with server-side revocation on logout/rotation
  - Role-based authorization (`ADMIN`, `USER`) enforced via `@PreAuthorize`
- **Event-Driven Analytics & Statistical Anomaly Detection**:
  - Kafka topic `flowguard.traffic.events` (partitioned by endpoint) with idempotent persistence (`request_id` deduplication) into `traffic_events` and minute-bucket rollups in `analytics_buckets`
  - Rolling mean, sample standard deviation, Z-score latency spike detection (`z >= 2.2`), blocked-ratio (`>= 25%`), and 5xx error-ratio (`>= 15%`) detection with automatic `HIGH`/`CRITICAL` incident creation
- **Google Gemini Operational Copilot** (`/api/v1/gemini/chat`):
  - Backend-only `GEMINI_API_KEY` integration (never exposed to browser) with multi-turn function calling (`getTrafficMetrics`, `getUserRequestHistory`, `getRateLimitPolicy`, `getServiceHealth`, `getIncidentDetails`, `getAnomalyDetails`)
  - Honest telemetry-grounded fallback when `GEMINI_API_KEY` is absent or unreachable (`geminiLive: false`)
  - Human-in-the-loop AI recommendation approval workflow (`POST /api/v1/intelligence/recommendations/{id}/approve`)
- **Observability**: Spring Boot Actuator (`/actuator/health`, `/actuator/prometheus`), Micrometer counters/timers, Prometheus scrape config, and pre-provisioned Grafana dashboard.

---

## Repository Structure

```text
FLOWGUARD-main/
├── src/                               # React + TypeScript + Vite frontend (15 screens)
│   ├── api/client.ts                  # Typed HTTP client with JWT auto-refresh
│   ├── context/FlowguardContext.tsx   # Global authenticated workspace state
│   ├── components/AppShell.tsx        # Navigation shell, environment/status bar
│   ├── pages/                         # 15 preserved enterprise SaaS screens
│   └── types/flowguard.ts             # Frontend TypeScript interfaces
├── backend/                           # Spring Boot 3.4.5 modular backend
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/
│       ├── main/java/io/flowguard/
│       │   ├── config/                # Security, Redis Lua beans, Kafka, Demo seed
│       │   ├── controller/            # 12 REST API controllers (/api/v1/*)
│       │   ├── gateway/               # 10-step GatewayRequestProcessor & /gateway/v1/*
│       │   ├── ratelimit/             # Redis Lua engine, DegradedLocal fallback, service
│       │   ├── events/                # Kafka producer/consumer + idempotent processor
│       │   ├── service/               # Auth, Policy, User, ApiKey, Analytics, Anomaly, Incident, Gemini, Audit, Settings
│       │   ├── security/              # JWT service, CorrelationIdFilter, CryptoHashUtil, ClientIpResolver
│       │   ├── domain/entity/         # 15 JPA entities & enums
│       │   ├── repository/            # 13 Spring Data JPA repositories
│       │   ├── dto/                   # Java record DTOs with Bean Validation
│       │   └── exception/             # ApiErrorResponse & GlobalExceptionHandler
│       ├── main/resources/
│       │   ├── application.yml        # PostgreSQL + Redis + Kafka production/Docker config
│       │   ├── application-local.yml  # Zero-infra H2 (PostgreSQL mode) local profile
│       │   ├── db/migration/          # Flyway V1__init_schema.sql & V2__seed_data.sql
│       │   └── lua/                   # Atomic token_bucket, sliding_window, fixed_window, leaky_bucket Lua scripts
│       └── test/                      # Unit & @SpringBootTest MockMvc integration tests
├── observability/                     # Prometheus & Grafana provisioning + dashboard JSON
├── scripts/traffic-simulator.mjs      # Reproducible HTTP 200 -> 429 burst verification script
├── docker-compose.yml                 # Full stack: Postgres 16, Redis 7, Kafka 3.8 KRaft, Backend, Frontend, Prometheus, Grafana
├── Dockerfile.frontend                # Multi-stage Vite build -> Nginx reverse proxy
├── nginx.conf                         # Serves SPA + proxies /api, /gateway, /actuator to backend
├── ARCHITECTURE.md                    # System architecture & Mermaid diagrams
├── REQUEST_FLOW.md                    # Detailed allowed & HTTP 429 request lifecycles
├── API_MAPPING.md                     # Screen-to-endpoint-to-service-to-table matrix
├── CODE_WALKTHROUGH.md                # Package-by-package guided code tour
├── SYSTEM_DESIGN.md                   # Distributed systems trade-offs & microservices evolution
├── LEARNING_ROADMAP.md                # 60-day structured full-stack & distributed systems curriculum
├── INTERVIEW_PREPARATION.md           # 100+ architecture, Java, Redis, Kafka & React interview Q&A
└── PROJECT_STATUS.md                  # Live verification log, test counts & environment notes
```

---

## Quick Start

### Option A: Docker Compose CORE / FULL (Recommended for Real Postgres + Redis + Kafka)

```bash
copy .env.example .env
# Optional: set GEMINI_API_KEY in .env for live Gemini 3.5 Flash Lite function calling
# CORE stack (~1.8 GB RAM cap on 8 GB hosts): PostgreSQL + Redis + Kafka + Backend + Frontend
START_DOCKER_CORE.bat
# Or manually:
docker compose up -d --build
# FULL monitoring stack (+ Prometheus & Grafana, ~2.3 GB RAM cap):
START_DOCKER_FULL.bat
```

Services started:
- **FLOWGUARD Web UI (Nginx)**: `http://localhost` (port `80`)
- **Backend API & Gateway**: `http://localhost:8080`
- **Prometheus** (`FULL` profile only): `http://localhost:9090`
- **Grafana** (`FULL` profile only): `http://localhost:3001`

### Option B: Cloud Deployment on Render (`$0` Minimal-Cost Single Container)

See [`DEPLOY_RENDER.md`](DEPLOY_RENDER.md) and [`render.yaml`](render.yaml) + [`Dockerfile.render`](Dockerfile.render):
- Builds a single Spring Boot + embedded React SPA Docker image (`SPRING_PROFILES_ACTIVE=production`, `-Xmx280m`) bound to `$PORT`, connected to Render PostgreSQL 16 + Render Key Value (`REDIS_URL`), with `FLOWGUARD_KAFKA_ENABLED=false` (explicit `async-local-fallback` unless connected to external SASL/TLS Kafka).

### Option C: Local Development Mode (No Docker / Postgres / Redis / Kafka Required)

1. **Start the Spring Boot backend (`local` profile using H2 PostgreSQL compatibility mode)**:
```bash
cd backend
mvn spring-boot:run -Dspring-boot.run.profiles=local
```
Or run the packaged JAR directly:
```bash
java -jar backend/target/flowguard-backend-1.0.0.jar --spring.profiles.active=local
```

2. **Start the React + Vite frontend** (proxies `/api`, `/gateway`, `/actuator` to `http://localhost:8080`):
```bash
npm install
npm run dev
```
Open `http://localhost:5173`.

> **Note on `local` profile**: Redis and Kafka are disabled/degraded transparently (`limiterMode: degraded_local`, `eventPipelineMode: async-local-fallback`), which is clearly surfaced in `/api/v1/system/status`, HTTP response header `X-Flowguard-Limiter-Mode`, and the UI header badge.

---

## Default Development Accounts

Configured via environment variables in `.env.example` / `application.yml` (`FLOWGUARD_DEMO_ENABLED=true`):

| Role | Email | Password |
|---|---|---|
| `ADMIN` | `alex.rivera@flowguard.io` | `FlowguardAdmin!2026` |
| `USER` | `ops@fintech-alpha.io` | `FlowguardUser!2026` |

*(Set `FLOWGUARD_DEMO_ENABLED=false` in production deployments.)*

---

## Verification & Testing

- **Full Backend & Frontend Verification Suite** (`14` JUnit 5/Mockito/MockMvc tests + `tsc --noEmit` + `vite build`):
  ```bash
  RUN_TESTS.bat
  ```
- **Reproducible Rate-Limit 429 & Infrastructure Showcase**:
  ```bash
  RUN_DEMO.bat
  ```
- **Security & QA**: See [`SECURITY_AUDIT.md`](SECURITY_AUDIT.md), [`FINAL_QA_REPORT.md`](FINAL_QA_REPORT.md), and [`INTERVIEW_READY.md`](INTERVIEW_READY.md) (architecture, request lifecycle, 50 interview Q&As, 5-minute demo script, resume bullets).
- **Known Limitations**:
  - Designed as a clean modular monolith (`io.flowguard`), not independently deployed microservices.
  - Render Free tier sleeps after 15m inactivity, expires Free Postgres after 30 days, and runs `async-local-fallback` for events unless external Kafka is configured.

---

## Environment Variables

See [`.env.example`](.env.example) and [`DEPLOY_RENDER.md`](DEPLOY_RENDER.md) for the complete list (`SPRING_PROFILES_ACTIVE`, `PORT`, `DATABASE_URL` / `DB_URL`, `REDIS_URL` / `REDIS_HOST`, `KAFKA_BOOTSTRAP_SERVERS`, `JWT_SECRET`, `FLOWGUARD_REDIS_FAILURE_MODE`, `FLOWGUARD_KAFKA_ENABLED`, `FLOWGUARD_DEMO_*`, `GEMINI_API_KEY`, `GEMINI_MODEL`, `CORS_ALLOWED_ORIGINS`).
