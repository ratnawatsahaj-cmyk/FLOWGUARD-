@echo off
title FLOWGUARD - Install WSL 2 and Docker Desktop (Requires Admin UAC)
setlocal

echo ========================================================
echo  FLOWGUARD Prerequisites Installer (WSL 2 + Docker Desktop)
echo ========================================================
echo.
echo [1/3] Writing 8 GB RAM cap to "%USERPROFILE%\.wslconfig"...
> "%USERPROFILE%\.wslconfig" (
  echo [wsl2]
  echo memory=3GB
  echo processors=2
  echo swap=2GB
  echo localhostForwarding=true
)

echo [2/3] Installing WSL 2 (Windows UAC approval required)...
powershell -NoProfile -Command "Start-Process wsl.exe -ArgumentList '--install','--no-distribution' -Verb RunAs -Wait"
if errorlevel 1 (
  echo [WARN] WSL 2 install exited non-zero or UAC was declined.
)

set "DOCKER_INST=%TEMP%\DockerDesktopInstaller.exe"
if not exist "%DOCKER_INST%" (
  echo [3/3] Downloading official Docker Desktop Installer (~577 MB)...
  curl.exe -fL -o "%DOCKER_INST%" "https://desktop.docker.com/win/main/amd64/Docker%%20Desktop%%20Installer.exe"
  if errorlevel 1 (
    echo [ERROR] Download failed. Install manually via: winget install -e --id Docker.DockerDesktop
    pause
    exit /b 1
  )
) else (
  echo [3/3] Using cached installer at "%DOCKER_INST%"...
)

echo Running Docker Desktop silent installer (Windows UAC approval required)...
powershell -NoProfile -Command "Start-Process -FilePath '%DOCKER_INST%' -ArgumentList 'install','--quiet','--accept-license','--backend=wsl-2' -Verb RunAs -Wait"

echo.
echo [DONE] Please RESTART Windows now so WSL 2 and Docker Desktop finish activating.
echo After restarting, double-click START_DOCKER_CORE.bat (or tell Antigravity to continue).
pause
