@echo off
rem Frontend Vue (Vite dev server) - http://localhost:5183 (proxy /api -> 8090)
cd /d "%~dp0frontend"
if not exist node_modules call npm install
call npm run dev
