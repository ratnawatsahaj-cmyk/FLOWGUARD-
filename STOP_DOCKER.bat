@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Stopping Docker Containers ^(Preserving Data^)
echo ========================================================
echo.

if exist "C:\Program Files\Docker\Docker\resources\bin\docker.exe" set "PATH=%PATH%;C:\Program Files\Docker\Docker\resources\bin"
where docker >nul 2>nul
if errorlevel 1 (
  echo [WARN] Docker CLI not found. Nothing to stop.
  exit /b 0
)

docker compose --profile full down
if errorlevel 1 (
  echo [ERROR] Failed to stop Docker services. Ensure Docker Desktop is running.
  exit /b 1
)

echo [OK] All FLOWGUARD containers stopped. Persistent volumes ^(postgres_data, redis_data, kafka_data^) preserved.
endlocal
