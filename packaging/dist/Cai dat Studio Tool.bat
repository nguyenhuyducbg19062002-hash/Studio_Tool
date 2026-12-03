@echo off
rem Cai Studio Tool vao %LOCALAPPDATA%\Programs\Studio Tool, tao icon Desktop + Start Menu roi mo app.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-desktop.ps1" -Source "%~dp0." -Launch
if errorlevel 1 (echo. & echo Cai dat LOI - xem thong bao o tren & pause & exit /b 1)
