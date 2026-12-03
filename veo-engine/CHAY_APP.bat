@echo off
chcp 65001 >nul
title Vidora Studio
cd /d "%~dp0"
set "PATH=C:\Program Files\nodejs;%PATH%"
set "ELECTRON_RUN_AS_NODE="
set "FLOW_API_MODE="
set "AVX_CONSOLE_LOG=0"
if exist "node_modules\electron\dist\electron.exe" (
    start "" "node_modules\electron\dist\electron.exe" "%~dp0."
    exit /b 0
)
call npm start
if errorlevel 1 pause
