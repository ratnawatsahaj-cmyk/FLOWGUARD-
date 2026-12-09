# FLOWGUARD — OWASP-Aligned Security Audit (`SECURITY_AUDIT.md`)

**Audit Date:** 2026-12-09  
**Scope:** Full source code (`io.flowguard` + `src/`), Git commit history, `.gitignore` / `.dockerignore`, Dockerfiles / `render.yaml`, and live production probes against `https://flowguard-jout.onrender.com/`.

---

## 1. Security Findings & Applied Fixes

| Severity | ID | Finding | Location | Resolution Status |
|---|---|---|---|---|
| **HIGH** | SEC-01 | **API Key Ownership IDOR & Cross-Tenant Listing**: `ApiKeyService.resolveOwner` allowed any authenticated `USER` to pass another user's `userCode` (e.g., `user_admin`) in `POST /api/v1/api-keys`, and `GET /api/v1/api-keys` returned keys across all users. | `ApiKeyController.java`, `ApiKeyService.java`, `ApiKeyRepository.java` | **FIXED Locally** — Non-`ADMIN` callers receive `403 Forbidden` (`AccessDeniedException`) if specifying another user, and `GET /api/v1/api-keys` scopes non-admins to their own keys (`findByOwnerEmailIgnoreCaseOrderByCreatedAtDesc`). |
| **MEDIUM** | SEC-02 | **Self-Registration Plan Escalation (`ENTERPRISE`)**: Live probe (`POST /api/v1/auth/register` with `"planCode":"ENTERPRISE"`) verified a public user could assign themselves `Enterprise` quota instead of `Free`. | `AuthService.java:85` | **FIXED Locally** — Public self-registration clamps `ENTERPRISE` down to `FREE`; only `ADMIN` (`PATCH /api/v1/users/{id}/plan`) can grant `ENTERPRISE`. |
| **MEDIUM** | SEC-03 | **Unrestricted Traffic Simulation Impersonation**: Live probe verified a low-privilege `USER` could call `POST /api/v1/traffic/simulate` impersonating `user_admin`. | `TrafficController.java:33`, `TrafficAnalyticsDtos.java:99` | **FIXED Locally** — Added `@PreAuthorize("hasRole('ADMIN')")` and Bean Validation `@Valid` + `@Min(1) @Max(250)`. |
| **LOW** | SEC-04 | **Unbounded Gemini Chat Prompt Input**: `GeminiChatRequest.message` lacked an upper length bound against oversized prompt payloads. | `GeminiAuditSettingsDtos.java:12` | **FIXED Locally** — Enforced `@Size(max = 2000)` on `GeminiChatRequest.message`. |
| **INFO** | SEC-05 | **Public Demo Endpoint `/gateway/v1/*` Accepts `?userId=`**: Demonstration gateway endpoints allow `?userId=` override for showcasing multi-user rate-limiting (`200 -> 429`). | `GatewayDemoController.java` | **Accepted by Design** — Clearly scoped to non-privileged `/gateway/v1/*` demo routes; control-plane state changes require JWT + `ADMIN`. |

---

## 2. Verified OWASP & Configuration Controls

- **Secrets & Git History (`git grep` + ZIP Scanner):** `0` secrets committed in `git rev-list --all`; `.env`, `*.zip`, and `.env.*` excluded in `.gitignore` & `.dockerignore`. `GEMINI_API_KEY` stays strictly server-side (never exposed to browser or JS bundle).
- **Production JWT Hardening (`JwtService.java`):** Rejects startup (`IllegalStateException`) if `production` profile uses the dev default secret; Render `render.yaml` sets `JWT_SECRET` via `generateValue: true` (`>= 256` bits).
- **BCrypt & Refresh Token Security:** Passwords hashed via `BCryptPasswordEncoder(10)`; refresh tokens use 48-byte CSPRNG tokens stored only as SHA-256 hashes (`CryptoHashUtil.sha256Hex`) with rotation and revocation on logout.
- **API Key Storage:** `fg_live_*` secrets hashed with SHA-256 (`api_keys.key_hash`); raw secret returned once at creation/rotation.
- **CORS (`SecurityConfig.java`):** Verified live against Render — `Origin: https://evil-attacker.example` rejected with **`403 Forbidden`**. Uses `setAllowedOriginPatterns` strictly from `CORS_ALLOWED_ORIGINS`.
- **Transport & Response Security Headers (Verified on `https://flowguard-jout.onrender.com/`):** `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Strict-Transport-Security: max-age=31536000 ; includeSubDomains`.
- **Public Actuator Protection (Verified on Render):** `/actuator/prometheus`, `/actuator/env`, and `/actuator/metrics` return **`401 Unauthorized`** publicly (`FLOWGUARD_PUBLIC_PROMETHEUS=false`). Only `/actuator/health` is public for Render liveness probes.
- **AI Tool Execution Safety:** `GeminiAssistantService` exposes only 6 read-only telemetry lookup functions to Gemini (`getTrafficMetrics`, `getUserRequestHistory`, `getRateLimitPolicy`, `getServiceHealth`, `getIncidentDetails`, `getAnomalyDetails`). Policy recommendations require explicit `ADMIN` click (`POST /api/v1/intelligence/recommendations/{id}/approve`).
- **SQL Injection / Input Validation / Error Handling:** All queries use Spring Data JPA derived queries or parameterized JPQL (`@Param`); Bean Validation (`@Valid`) and `GlobalExceptionHandler` prevent raw stacktrace leakage.
