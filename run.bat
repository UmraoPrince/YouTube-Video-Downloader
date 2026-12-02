@echo off
title QuickFetch Launcher
echo ========================================================
echo        Starting QuickFetch Video Downloader
echo ========================================================
echo.

echo [1/3] Starting Backend (Spring Boot on port 8080)...
start "QuickFetch - Backend" cmd /k "cd /d %~dp0backend && mvnw.cmd spring-boot:run"

echo [2/3] Starting Frontend (React on port 5173)...
start "QuickFetch - Frontend" cmd /k "cd /d %~dp0frontend && npm run dev"

echo [3/3] Opening browser at http://localhost:5173...
timeout /t 6 /nobreak >nul
start http://localhost:5173

echo.
echo ========================================================
echo QuickFetch is starting!
echo Backend:  http://localhost:8080
echo Frontend: http://localhost:5173
echo ========================================================
pause
