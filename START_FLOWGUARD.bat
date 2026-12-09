@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Starting Local Control Plane ^& Web UI
echo ========================================================
echo.

where java >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Java is not installed or not in PATH. Install JDK 21+ and retry.
  pause
  exit /b 1
)

where node >nul 2>nul
if errorlevel 1 (
  echo [ERROR] Node.js is not installed or not in PATH. Install Node.js 20+ and retry.
  pause
  exit /b 1
)

REM Load optional GEMINI_API_KEY / GEMINI_MODEL from .env without overriding local H2 profile DB settings
if exist "%~dp0.env" (
  for /f "usebackq tokens=1,* delims==" %%A in ("%~dp0.env") do (
    if /I "%%A"=="GEMINI_API_KEY" if not "%%B"=="" set "GEMINI_API_KEY=%%B"
    if /I "%%A"=="GEMINI_MODEL" if not "%%B"=="" set "GEMINI_MODEL=%%B"
  )
)

REM Check for port conflicts on 8080 and 5173
netstat -ano | findstr ":8080 " | findstr "LISTENING" >nul 2>nul
if not errorlevel 1 (
  echo [WARN] Port 8080 is already in use. Run STOP_FLOWGUARD.bat first if an older instance is running.
)

netstat -ano | findstr ":5173 " | findstr "LISTENING" >nul 2>nul
if not errorlevel 1 (
  echo [WARN] Port 5173 is already in use. Run STOP_FLOWGUARD.bat first if an older instance is running.
)

set "JAR_PATH=%~dp0backend\target\flowguard-backend-1.0.0.jar"
if not exist "%JAR_PATH%" (
  echo [INFO] Packaged JAR not found. Building Spring Boot backend with Maven...
  where mvn >nul 2>nul
  if errorlevel 1 (
    echo [ERROR] Maven ^(mvn^) not found and prebuilt JAR is missing.
    pause
    exit /b 1
  )
  call mvn -f "%~dp0backend\pom.xml" -DskipTests package
  if errorlevel 1 (
    echo [ERROR] Backend Maven build failed.
    pause
    exit /b 1
  )
)

if not exist "%~dp0node_modules" (
  echo [INFO] Installing frontend dependencies...
  call npm install
  if errorlevel 1 (
    echo [ERROR] npm install failed.
    pause
    exit /b 1
  )
)

echo [1/3] Starting FLOWGUARD Spring Boot Backend ^(local profile on port 8080^)...
start "FLOWGUARD-Backend" cmd /k "cd /d ""%~dp0backend"" && java -Xms128m -Xmx384m -jar ""target\flowguard-backend-1.0.0.jar"" --spring.profiles.active=local"

echo [2/3] Starting FLOWGUARD Vite Frontend ^(port 5173^)...
start "FLOWGUARD-Frontend" cmd /k "cd /d ""%~dp0"" && npm run dev"

echo [3/3] Waiting for backend health check ^(http://127.0.0.1:8080/actuator/health^)...
powershell -NoProfile -Command "$deadline = (Get-Date).AddSeconds(60); while ((Get-Date) -lt $deadline) { try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 2; if ($r.StatusCode -eq 200) { exit 0 } } catch {}; Start-Sleep -Seconds 1 }; exit 1"
if errorlevel 1 (
  echo [WARN] Backend did not respond within 60s. Check the FLOWGUARD-Backend terminal window for details.
) else (
  echo [OK] FLOWGUARD is UP! Opening http://localhost:5173 ...
  start "" "http://localhost:5173"
)

echo.
echo Demo Credentials:
echo   Admin : alex.rivera@flowguard.io  /  FlowguardAdmin!2026
echo   User  : ops@fintech-alpha.io      /  FlowguardUser!2026
echo.
echo Run STOP_FLOWGUARD.bat to stop both servers cleanly, or CHECK_HEALTH.bat to verify status.
endlocal
