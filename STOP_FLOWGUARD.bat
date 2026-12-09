@echo off
setlocal
echo ========================================================
echo   FLOWGUARD - Stopping Local Servers ^(8080 ^& 5173^)
echo ========================================================

taskkill /FI "WINDOWTITLE eq FLOWGUARD-Backend*" /T /F >nul 2>nul
taskkill /FI "WINDOWTITLE eq FLOWGUARD-Frontend*" /T /F >nul 2>nul

for %%P in (8080 5173) do (
  for /f "tokens=5" %%A in ('netstat -ano ^| findstr ":%%P " ^| findstr "LISTENING"') do (
    echo Stopping PID %%A on port %%P...
    taskkill /PID %%A /T /F >nul 2>nul
  )
)

echo [OK] FLOWGUARD local processes stopped.
endlocal
