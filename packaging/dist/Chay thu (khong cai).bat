@echo off
rem Chay Studio Tool ngay tu thu muc giai nen (khong cai, khong tao icon).
rem -Dark.noRedirect: chay DUNG ban nay, khong chuyen sang ban da cai (thu ban moi truoc khi cai).
cd /d "%~dp0"
start "" "%~dp0runtime\bin\javaw.exe" -Dark.desktop=true -Dark.noRedirect=true -Dfile.encoding=UTF-8 -XX:MaxRAMPercentage=30 -XX:+UseStringDeduplication -jar "%~dp0app\studio-tool-backend.jar"
