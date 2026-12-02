@echo off
REM ============================================================
REM  AI Interview Platform - one-click service launcher
REM  Safe to run multiple times: already-running services are skipped.
REM  Each service runs in its own window (immune to Claude Code reaping).
REM  Per-service wrappers: run-backend.bat / run-frontend.bat / run-agent.bat
REM ============================================================
cd /d E:\IDEAWork\ai-interview-platform
set ROOT=E:\IDEAWork\ai-interview-platform
set LOG=%ROOT%\start-all.log

echo [%date% %time%] start-all invoked >> "%LOG%"

echo [1/6] Checking MySQL...
netstat -ano | find "LISTENING" | find ":3306" >nul
if errorlevel 1 (
    echo [%time%] MySQL port3306 not listening >> "%LOG%"
    echo   MySQL not running. Start as Administrator: net start MySQL80_2
)

echo [2/6] Checking Redis...
netstat -ano | find "LISTENING" | find ":6379" >nul
if errorlevel 1 (
    echo [%time%] starting Redis >> "%LOG%"
    start "Redis-6379" /min cmd /k "E:\redis\redis-server.exe E:\redis\redis.windows.conf"
)

echo [3/6] Checking MinIO...
netstat -ano | find "LISTENING" | find ":9000" >nul
if errorlevel 1 (
    echo [%time%] starting MinIO >> "%LOG%"
    start "MinIO-9000" /min cmd /k "E:\minio\minio.exe server E:\minio\data --console-address :9001"
)

echo [4/6] Checking Backend...
netstat -ano | find "LISTENING" | find ":9080" >nul
if errorlevel 1 (
    echo [%time%] starting Backend via run-backend.bat >> "%LOG%"
    start "Backend-9080" cmd /k "%ROOT%\run-backend.bat"
)

echo [5/6] Checking Agent...
netstat -ano | find "LISTENING" | find ":8000" >nul
if errorlevel 1 (
    echo [%time%] starting Agent via run-agent.bat >> "%LOG%"
    start "Agent-8000" cmd /k "%ROOT%\run-agent.bat"
)

echo [6/6] Checking Frontend...
netstat -ano | find "LISTENING" | find ":80 " >nul
if errorlevel 1 (
    echo [%time%] starting Frontend via run-frontend.bat >> "%LOG%"
    start "Frontend-80" cmd /k "%ROOT%\run-frontend.bat"
)

echo [%date% %time%] start-all finished >> "%LOG%"
echo.
echo All checks done. Open http://localhost in your browser.
timeout /t 8 >nul
