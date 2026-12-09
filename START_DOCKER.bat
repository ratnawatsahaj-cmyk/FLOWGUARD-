@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Starting Full Docker Infrastructure Stack
echo ========================================================
echo.

where docker >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Docker CLI not found on this machine.
  echo         Install Docker Desktop ^(https://www.docker.com/products/docker-desktop/^)
  echo         or run START_FLOWGUARD.bat for Zero-Infra Local Mode.
  pause
  exit /b 1
)

docker info >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Docker daemon is not running. Start Docker Desktop and retry.
  pause
  exit /b 1
)

if not exist "%~dp0.env" (
  if exist "%~dp0.env.example" (
    echo [INFO] Creating .env from .env.example...
    copy "%~dp0.env.example" "%~dp0.env" >nul
  )
)

echo [INFO] Building and starting PostgreSQL 16, Redis 7, Kafka KRaft, Backend, Frontend, Prometheus, Grafana...
docker compose up --build
endlocal
