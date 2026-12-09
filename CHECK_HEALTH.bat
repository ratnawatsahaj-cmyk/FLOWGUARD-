@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Application ^& Infrastructure Health Check
echo ========================================================
echo.

echo [1/4] Checking Backend Actuator Health ^(http://127.0.0.1:8080/actuator/health^)...
powershell -NoProfile -Command "try { $r = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 3; Write-Output ('  [OK] Actuator status=' + $r.status) } catch { Write-Output '  [FAIL] Backend not reachable on port 8080'; exit 1 }"
if errorlevel 1 goto :check_frontend

echo [2/4] Checking Live Runtime Infrastructure Mode ^(/api/v1/system/status^)...
powershell -NoProfile -Command "try { $s = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/api/v1/system/status' -TimeoutSec 3; Write-Output ('  Profile=' + $s.activeProfile + ' | DB=' + $s.databaseUp + ' | Redis=' + $s.redisUp + ' | Kafka=' + $s.kafkaUp + ' | GeminiKey=' + $s.geminiConfigured + ' | Limiter=' + $s.limiterMode) } catch { Write-Output '  [WARN] /api/v1/system/status check failed' }"

:check_frontend
echo [3/4] Checking Frontend Web UI ^(http://127.0.0.1:5173 or http://127.0.0.1:80^)...
powershell -NoProfile -Command "$ok = $false; try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:5173/' -TimeoutSec 2; if ($r.StatusCode -eq 200) { Write-Output '  [OK] Vite Local UI reachable at http://localhost:5173'; $ok = $true } } catch {}; try { $r2 = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:80/' -TimeoutSec 2; if ($r2.StatusCode -eq 200) { Write-Output '  [OK] Docker Nginx UI reachable at http://localhost'; $ok = $true } } catch {}; if (-not $ok) { Write-Output '  [WARN] No frontend detected on ports 5173 or 80' }"

if exist "C:\Program Files\Docker\Docker\resources\bin\docker.exe" set "PATH=%PATH%;C:\Program Files\Docker\Docker\resources\bin"
echo [4/4] Checking Docker Infrastructure Status...
where docker >nul 2>nul
if errorlevel 1 (
  echo   [INFO] Docker CLI is not installed ^(Local Mode active via H2 + degraded_local^).
) else (
  docker info >nul 2>nul
  if errorlevel 1 (
    echo   [WARN] Docker CLI installed, but Docker Desktop daemon is not running.
  ) else (
    docker compose --profile full ps
  )
)

echo.
endlocal
