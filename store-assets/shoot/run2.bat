@echo off
cd /d "%~dp0"
echo RUNNING > run2.status
powershell -NoProfile -ExecutionPolicy Bypass -File run2.ps1
echo DONE %ERRORLEVEL% > run2.status
