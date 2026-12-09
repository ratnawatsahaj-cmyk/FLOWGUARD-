# FLOWGUARD — Render Cloud Deployment Guide (`DEPLOY_RENDER.md`)

## 1. Architecture Overview (Minimal-Cost Single Web Service)
Render does not run multi-container `docker-compose.yml` stacks inside a single free service. Instead, FLOWGUARD uses a **unified Docker Web Service** (`Dockerfile.render`) plus Render managed datastores defined in `render.yaml`:

- **`flowguard` (Render Web Service, Free Plan — `512 MB` RAM)**:
  - Multi-stage `Dockerfile.render` builds the React + TypeScript + Vite SPA (`dist/`), copies it into Spring Boot's classpath `static/` resources, and serves BOTH UI (`/`, `/index.html`, `/assets/*`) and REST/Gateway APIs (`/api/**`, `/gateway/**`, `/actuator/health`) on Render's injected `$PORT`.
  - Runs with `SPRING_PROFILES_ACTIVE=production` and JVM heap capped (`-Xms64m -Xmx280m -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC`) to stay safely within 512 MB RAM.
- **`flowguard-db` (Render PostgreSQL 16, Free Plan)**:
  - Linked via `DATABASE_URL` (`fromDatabase: connectionString`), automatically parsed into JDBC URL + credentials by `RenderUrlEnvironmentPostProcessor`.
  - Runs Flyway migrations `V1__init_schema.sql` and `V2__seed_data.sql` cleanly at boot.
- **`flowguard-redis` (Render Key Value / Valkey, Free Plan — `25 MB` RAM)**:
  - Linked via `REDIS_URL` (`fromService: connectionString`) on Render's private internal network (`ipAllowList: []`).
  - Powers atomic Redis Lua rate limiting (`token_bucket.lua`, `sliding_window.lua`, `fixed_window.lua`, `leaky_bucket.lua`). Falls back transparently to `DEGRADED_LOCAL` only if Redis becomes unreachable (`X-Flowguard-Limiter-Mode`).
- **Apache Kafka (`FLOWGUARD_KAFKA_ENABLED=false` by default on `$0` tier)**:
  - Render does not offer free managed Kafka. In free-tier cloud mode, async ingestion uses `async-local-fallback` transparently (clearly reported in `/api/v1/system/status`).
  - To enable real Kafka in the cloud, provision an external free/managed cluster (e.g., Redpanda Cloud / Confluent Cloud) and set:
    `FLOWGUARD_KAFKA_ENABLED=true`, `KAFKA_BOOTSTRAP_SERVERS=...`, `KAFKA_SECURITY_PROTOCOL=SASL_SSL`, `KAFKA_SASL_MECHANISM=SCRAM-SHA-256` (or `PLAIN`), `KAFKA_SASL_JAAS_CONFIG=...`.
- **Prometheus & Grafana**: Not required or deployed in free Render mode; `/actuator/prometheus` is restricted to `ADMIN` role when `FLOWGUARD_PUBLIC_PROMETHEUS=false`.

---

## 2. Required Environment Variables on Render

| Variable | Source / Required Value | Service |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `production` | Web (`flowguard`) |
| `DATABASE_URL` | Auto-injected via `render.yaml` (`flowguard-db`) | Web |
| `REDIS_URL` | Auto-injected via `render.yaml` (`flowguard-redis`) | Web |
| `JWT_SECRET` | Auto-generated (`generateValue: true`, >= 32 bytes; dev default is rejected in `production`) | Web |
| `GEMINI_API_KEY` | **Manual Secret (`sync: false`)** — free Google AI Studio key from `https://aistudio.google.com/apikey` | Web |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | Web |
| `FLOWGUARD_DEMO_ENABLED` | `false` (keep `false` in production; register an account at `/#/login` or set `true` temporarily with non-default passwords) | Web |
| `FLOWGUARD_KAFKA_ENABLED` | `false` (`true` only if external managed Kafka credentials are configured) | Web |
| `CORS_ALLOWED_ORIGINS` | `https://*.onrender.com` (or your exact custom domain) | Web |

---

## 3. Exact GitHub & Render Blueprint Deployment Steps

### Step 1: Push Source to GitHub (Never Commit `.env`)
```bash
git init
git add .
git status   # Verify .env and *.zip are NOT listed!
git commit -m "FLOWGUARD production & Render deployment release"
git branch -M main
git remote add origin https://github.com/<your-username>/<your-repo>.git
git push -u origin main
```

### Step 2: Deploy via Render Blueprint (`render.yaml`)
1. Sign in to **https://dashboard.render.com**.
2. Click **New +** -> **Blueprint**.
3. Connect your GitHub account and select your FLOWGUARD repository (`main` branch).
4. Render detects **`render.yaml`** (`flowguard`, `flowguard-db`, `flowguard-redis`).
5. When prompted for `GEMINI_API_KEY` (`sync: false`), paste your Google AI Studio API key (or leave empty to run deterministic telemetry fallback).
6. Click **Apply / Deploy Blueprint**.
7. Wait for initial Docker build (`~3-5 minutes`) and Flyway DB initialization, then open your `https://flowguard-xxxx.onrender.com` URL and verify `/actuator/health` and `/api/v1/system/status`.

---

## 4. Free-Tier Limitations (`$0/month` Budget)
- **Web Service Sleep**: Render Free web services spin down after 15 minutes of inactivity (~20–50s cold start on first request).
- **PostgreSQL 30-Day Expiry**: Render Free Postgres databases hold 1 GB and automatically expire 30 days after creation unless upgraded (`Starter`) or backed up via `pg_dump`.
- **Key Value Ephemeral Memory**: Render Free Key Value (`25 MB`) has no disk persistence; active rate-limit counters reset on Redis restart.
- **512 MB Container RAM**: JVM is tuned to `-Xmx280m` + SerialGC to prevent OOM kills.
