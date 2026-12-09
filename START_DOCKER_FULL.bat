@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Starting Docker FULL Stack
echo   CORE + Prometheus + Grafana Monitoring
echo ========================================================
echo.

if exist "C:\Program Files\Docker\Docker\resources\bin\docker.exe" set "PATH=%PATH%;C:\Program Files\Docker\Docker\resources\bin"
where docker >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Docker CLI is not installed. See SETUP_GUIDE.md or use START_FLOWGUARD.bat.
  exit /b 1
)

docker info >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Docker daemon is not running. Start Docker Desktop and retry.
  exit /b 1
)

if not exist "%~dp0.env" (
  if exist "%~dp0.env.example" (
    echo [INFO] Creating .env from .env.example...
    copy "%~dp0.env.example" "%~dp0.env" >nul
  )
)

echo [1/3] Building and starting FULL profile containers ^(Postgres, Redis, Kafka, Backend, Frontend, Prometheus, Grafana^)...
docker compose --profile full up -d --build
if errorlevel 1 (
  echo [ERROR] Docker FULL startup failed. On 8 GB RAM laptops, try START_DOCKER_CORE.bat first.
  exit /b 1
)

echo [2/3] Waiting for FLOWGUARD backend health check ^(http://127.0.0.1:8080/actuator/health^)...
powershell -NoProfile -Command "$deadline = (Get-Date).AddSeconds(120); while ((Get-Date) -lt $deadline) { try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 3; if ($r.StatusCode -eq 200) { exit 0 } } catch {}; Start-Sleep -Seconds 2 }; exit 1"
if errorlevel 1 (
  echo [WARN] Backend did not pass health check within 120s. Run: docker compose --profile full ps
  exit /b 1
)

echo [3/3] Opening FLOWGUARD Web UI ^(http://localhost^)...
docker compose --profile full ps
start "" "http://localhost"

echo.
echo [OK] FLOWGUARD Docker FULL is UP!
echo      UI         : http://localhost
echo      API        : http://localhost:8080
echo      Prometheus : http://localhost:9090
echo      Grafana    : http://localhost:3001  ^(admin / flowguard_grafana_dev^)
echo      Stop       : Run STOP_DOCKER.bat
endlocal
