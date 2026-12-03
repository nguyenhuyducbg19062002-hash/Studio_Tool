@echo off
chcp 65001 >nul
cd /d "%~dp0"
set "PATH=C:\Program Files\nodejs;%PATH%"
call npm ci
if errorlevel 1 (pause & exit /b 1)
echo Cai dat xong. Mo CHAY_APP.bat de chay.
pause
