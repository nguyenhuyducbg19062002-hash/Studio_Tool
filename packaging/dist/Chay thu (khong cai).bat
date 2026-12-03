@echo off
rem Chay Studio Tool ngay tu thu muc giai nen (khong cai, khong tao icon).
cd /d "%~dp0"
start "" "%~dp0runtime\bin\javaw.exe" -Dark.desktop=true -Dfile.encoding=UTF-8 -Xmx2g -jar "%~dp0app\studio-tool-backend.jar"
