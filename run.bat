@echo off
cd /d "%~dp0"
echo RUNNING > run.status
call tools\job.bat > run3.log 2>&1
echo DONE %ERRORLEVEL% > run.status
