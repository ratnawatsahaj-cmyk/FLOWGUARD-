# FLOWGUARD — 5-Minute Live Demonstration Script

**Goal**: Show a complete end-to-end distributed rate-limiting, traffic simulation, statistical anomaly detection, incident investigation, and Gemini operational copilot workflow live in ~5 minutes.

---

## Pre-Demo Preparation (30 Seconds Before Presenting)

1. Double-click **`START_FLOWGUARD.bat`** in the project root (or run it from terminal).
   - Starts Spring Boot Control Plane (`--spring.profiles.active=local`) on `http://localhost:8080` and React UI on `http://localhost:5173`.
   - Automatically opens `http://localhost:5173` once `/actuator/health` is `UP`.
2. *(Optional)* Set `GEMINI_API_KEY` before starting if you want live Google Gemini API tool-calling instead of backend-grounded synthesis.

---

## Minute 0:00 – 0:45 | Admin Authentication & Control Plane Overview

1. On the **Login** screen (`#/login`):
   - Note the notice showing `Development Demo Accounts Active` (`alex.rivera@flowguard.io`).
   - Enter password **`FlowguardAdmin!2026`** and click **Sign In to FLOWGUARD**.
   - Point out that authentication hits `POST /api/v1/auth/login` (BCrypt password verification + JWT access/refresh token pair).
2. On **Overview Dashboard** (`#/overview`):
   - Highlight the top status pill (`Backend Live · degraded_local` when running without Redis, or `Redis + Kafka Live` in Docker Compose).
   - Point out **Total Requests**, **Blocked Requests (429)**, **P50/P95/P99 latencies**, **Active Incidents**, and the **Live Traffic Feed** with explicit `SEED` vs `SIM` vs `LIVE` tags.

---

## Minute 0:45 – 1:45 | Create Rate-Limit Policy & Issue API Key

1. Open **Rate Limiting** (`#/rate-limiting`) -> click **+ Create Policy**.
2. Fill in a strict live policy so 429 enforcement triggers fast during the demo:
   - **Policy Name**: `Orders Demo Guard`
   - **Algorithm**: `Fixed Window`
   - **Max Requests**: `5` | **Time Window**: `1 minute` | **Burst Capacity**: `0`
   - **Target Endpoint**: `/api/v1/orders`
   - **Scope**: `Per User ID + API Key`
   - Click **Save Policy** -> **Confirm & Deploy**.
3. Open **API Keys** (`#/api-keys`) -> click **+ Generate API Key**:
   - Name: `Demo Merchant Key`, Owner: `user_102`, click **Generate Key**.
   - Highlight the **API Key Generated (Shown Once)** modal: FLOWGUARD stores only `SHA-256(keyHash)` in DB; the raw `fg_live_...` secret is never retrievable again. Copy or note it and click **Done**.

---

## Minute 1:45 – 3:00 | Normal Traffic vs. HTTP 429 Burst Blocking

1. Run **`RUN_DEMO.bat`** in a side terminal **OR** open **API Traffic** (`#/api-traffic`) in the browser:
   - **Normal Traffic**: Click **Preset: Normal Traffic (8 req)** -> `/api/v1/products` for `user_204` returns `8 allowed, 0 blocked (200 OK)` labeled `SIM`.
   - **Suspicious Auth Spike**: Click **Preset: Suspicious Auth Spike (429 Trigger)** -> sends 26 requests through `/api/v1/auth/login` against `pol-2` (Sliding Window `20 req/min`) -> shows `20 allowed, 6 blocked (429)`.
   - **Optional Terminal Proof of HTTP 429 Headers**:
     ```powershell
     node scripts/traffic-simulator.mjs http://localhost:8080 /gateway/v1/auth/login 25 user_412
     ```
     Show `HTTP 429 Too Many Requests` + `Retry-After` + `X-RateLimit-Remaining: 0` + `X-Flowguard-Limiter-Mode`.
2. Scroll down to the **Searchable Request Logs** table on **API Traffic** to show the newly persisted `429 Rate Limited` rows, then flip back to **Overview** (`#/overview`) to confirm KPIs & charts updated dynamically.

---

## Minute 3:00 – 4:00 | Statistical Anomaly Detection & Incident Management

1. Open **AI Intelligence** (`#/ai-intelligence`):
   - Show **Statistical Anomaly Detections** (`zScore`, `blockedRatio`, evidence string) and **Consumer Risk Assessment** (`user_102` / `user_412`).
   - Show the guardrail pill: *AI never auto-modifies production policies* — click **Approve Recommendation** on a pending proposal and confirm it mutates the target policy + logs an audit event.
2. Open **Incidents** (`#/incidents`) -> click **Inspect Details** on `INC-4821` (or any auto-detected incident):
   - Show **Event Timeline & Investigation History** and **Root Cause & Remediation**.
   - Click **Resolve Incident** -> watch status update to `Resolved` and timeline append an entry.

---

## Minute 4:00 – 5:00 | Gemini Operational Copilot, Microservices, Audit Logs & Cleanup

1. Open **Gemini Assistant** (`#/gemini-assistant`):
   - Click **Why is my Payment API experiencing high latency?**
   - Point out the status badge (`Gemini API Key Configured` vs `GEMINI_API_KEY Unset (Grounded Fallback)`), the executed telemetry tool chips (`✓ getTrafficMetrics`, `✓ getRateLimitPolicy`, `✓ getIncidentDetails`, `✓ getAnomalyDetails`), and structured recommendation requiring admin approval.
2. Briefly open **Microservices** (`#/microservices`) to show live DB/Redis/Kafka/Gemini probe status, and **Audit Logs** (`#/audit-logs`) to show immutable entries for login, policy creation, API key generation, AI approval, and incident resolution.
3. Click user profile -> **Sign Out** (revokes refresh token cleanly).
