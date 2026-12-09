# FLOWGUARD — Windows Setup & Operations Guide

## 1. Prerequisites

### Mode A: Local Zero-Infra Mode (Recommended for Quick Windows Demo)
- **Java JDK 21+** (Tested on Oracle JDK 26 targeting `--release 21`)
- **Node.js 20+ & npm** (Tested on Node v25.2.1 / npm 11.6.2)
- *(Optional)* **Apache Maven 3.9+** — only required if rebuilding [`backend/target/flowguard-backend-1.0.0.jar`](backend/target/flowguard-backend-1.0.0.jar) after editing Java files.

### Mode B: Full Production-Like Container Stack
- **Docker Desktop for Windows** (with WSL2 enabled) providing PostgreSQL 16, Redis 7, Apache Kafka 3.8 (KRaft), Prometheus, and Grafana.

---

## 2. One-Click Windows Scripts (Project Root)

| Script | Purpose |
|---|---|
| `START_FLOWGUARD.bat` | Checks Java/Node/ports, uses prebuilt JAR (or compiles if missing), starts Spring Boot (`local` profile on `:8080`) + Vite (`:5173`), waits for `/actuator/health`, and opens `http://localhost:5173`. |
| `STOP_FLOWGUARD.bat` | Cleanly terminates FLOWGUARD terminal windows and any processes listening on ports `8080` and `5173`. |
| `RUN_DEMO.bat` | Executes the 11-step interactive showcase (`scripts/showcase-demo.mjs`) against `http://localhost:8080`. |
| `RUN_TESTS.bat` | Runs backend `mvn test`, frontend `npm run lint` (`tsc --noEmit`), and `npm run build` (`vite build`). |
| `START_DOCKER.bat` | Verifies Docker daemon, creates `.env` from `.env.example` if needed, and runs `docker compose up --build`. |

---

## 3. Manual Setup & Commands (PowerShell / CMD)

### First-Time Dependency Setup
```powershell
cd C:\Users\ratna\Downloads\FLOWGUARD-main\FLOWGUARD-main
npm install
mvn -f backend\pom.xml package
```

### Start Manually in Two Terminals
Terminal 1 (Backend):
```powershell
java -jar backend\target\flowguard-backend-1.0.0.jar --spring.profiles.active=local
```
Terminal 2 (Frontend):
```powershell
npm run dev
```
Open **`http://localhost:5173`**.

---

## 4. Enabling Live Google Gemini AI (Optional, Free Tier Supported)

By default, if `GEMINI_API_KEY` is unset, FLOWGUARD runs in **Backend-Grounded Fallback** mode (`geminiLive: false`) using live database telemetry so no paid API key is needed for demos.

To enable live Gemini 2.5 Flash function calling:
1. Obtain a key from Google AI Studio.
2. In PowerShell before starting the backend:
   ```powershell
   $env:GEMINI_API_KEY="your_actual_gemini_api_key"
   .\START_FLOWGUARD.bat
   ```
   Or put `GEMINI_API_KEY=...` inside `.env` when using `START_DOCKER.bat`.
3. Never place `GEMINI_API_KEY` in `VITE_*` frontend variables — it stays strictly inside Spring Boot (`GeminiAssistantService`).

---

## 5. Ports & URLs Reference

| Service | Local Mode URL | Docker Compose URL |
|---|---|---|
| React Control Plane UI | `http://localhost:5173` | `http://localhost` (Nginx port `80`) |
| Spring Boot Backend & Gateway | `http://localhost:8080` | `http://localhost:8080` |
| Actuator Health / Prometheus | `http://localhost:8080/actuator/health` | `http://localhost:8080/actuator/prometheus` |
| Prometheus UI | — | `http://localhost:9090` |
| Grafana Dashboard | — | `http://localhost:3001` (`admin` / `flowguard_grafana_dev`) |

---

## 6. Troubleshooting Common Windows Issues

- **Port `8080` or `5173` already in use**: Run `STOP_FLOWGUARD.bat` before re-running `START_FLOWGUARD.bat`.
- **Docker command not found**: Install Docker Desktop for Windows or use `START_FLOWGUARD.bat` (`local` profile with H2 PostgreSQL mode + degraded local fallback).
- **Local H2 database reset**: Stop servers via `STOP_FLOWGUARD.bat` and delete `backend\data\flowguard-local*` if you want a fresh Flyway + seed state.
