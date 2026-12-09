@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Starting Docker CORE Stack ^(8 GB RAM Optimized^)
echo   Services: PostgreSQL + Redis + Kafka + Backend + Frontend
echo ========================================================
echo.

if exist "C:\Program Files\Docker\Docker\resources\bin\docker.exe" set "PATH=%PATH%;C:\Program Files\Docker\Docker\resources\bin"
where docker >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Docker CLI is not installed on this machine.
  echo         1. Install WSL 2 in Admin PowerShell: wsl --install
  echo         2. Reboot Windows, then install Docker Desktop ^(https://www.docker.com/products/docker-desktop/^)
  echo         3. Backup option ready now: run START_FLOWGUARD.bat ^(local mode^).
  exit /b 1
)

docker info >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Docker daemon is not running. Start Docker Desktop, wait until Engine is green, and retry.
  exit /b 1
)

if not exist "%~dp0.env" (
  if exist "%~dp0.env.example" (
    echo [INFO] Creating .env from .env.example...
    copy "%~dp0.env.example" "%~dp0.env" >nul
  )
)

echo [1/3] Building and starting CORE containers in detached mode...
docker compose up -d --build
if errorlevel 1 (
  echo [ERROR] Docker CORE startup failed. Check container logs via: docker compose logs --tail=50
  exit /b 1
)

echo [2/3] Waiting for FLOWGUARD backend health check ^(http://127.0.0.1:8080/actuator/health^)...
powershell -NoProfile -Command "$deadline = (Get-Date).AddSeconds(120); while ((Get-Date) -lt $deadline) { try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 3; if ($r.StatusCode -eq 200) { exit 0 } } catch {}; Start-Sleep -Seconds 2 }; exit 1"
if errorlevel 1 (
  echo [WARN] Backend did not pass health check within 120s. Checking container state:
  docker compose ps
  exit /b 1
)

echo [3/3] Opening FLOWGUARD Web UI ^(http://localhost^)...
docker compose ps
start "" "http://localhost"

echo.
echo [OK] FLOWGUARD Docker CORE is UP!
echo      UI      : http://localhost
echo      API     : http://localhost:8080
echo      Admin   : alex.rivera@flowguard.io / FlowguardAdmin!2026
echo      Stop    : Run STOP_DOCKER.bat ^(keeps database data^)
endlocal
