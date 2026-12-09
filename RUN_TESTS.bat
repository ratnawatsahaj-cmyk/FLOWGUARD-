@echo off
setlocal
cd /d "%~dp0"

echo ========================================================
echo   FLOWGUARD - Running Full Backend ^& Frontend Test Suite
echo ========================================================
echo.

echo [1/3] Running Spring Boot Backend Tests ^(Maven + JUnit 5 + MockMvc^)...
call mvn -f "%~dp0backend\pom.xml" test
if errorlevel 1 (
  echo [FAIL] Backend tests failed.
  exit /b 1
)

echo.
echo [2/3] Running Frontend TypeScript Check ^(tsc --noEmit^)...
call npm run lint
if errorlevel 1 (
  echo [FAIL] Frontend TypeScript check failed.
  exit /b 1
)

echo.
echo [3/3] Running Frontend Production Vite Build...
call npm run build
if errorlevel 1 (
  echo [FAIL] Frontend production build failed.
  exit /b 1
)

echo.
echo [PASS] All Backend Tests, TypeScript Checks, and Production Builds Passed!
endlocal
