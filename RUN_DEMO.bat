@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Running 11-Step Interactive Showcase Demo
echo ========================================================
echo.

powershell -NoProfile -Command "try { $r = Invoke-WebRequest -UseBasicParsing -Uri 'http://127.0.0.1:8080/actuator/health' -TimeoutSec 2; if ($r.StatusCode -eq 200) { exit 0 } } catch {}; exit 1"
if errorlevel 1 (
  echo [ERROR] FLOWGUARD backend is not running on http://localhost:8080.
  echo         Please run START_FLOWGUARD.bat first, wait for startup, then run RUN_DEMO.bat.
  exit /b 1
)

node "%~dp0scripts\showcase-demo.mjs" http://localhost:8080
if errorlevel 1 (
  echo [FAIL] Showcase demo failed.
  exit /b 1
)
endlocal
