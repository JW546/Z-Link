@echo off
setlocal
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0tools\start_platform.ps1"
set "DEPLOY_EXIT_CODE=%ERRORLEVEL%"
if not "%DEPLOY_EXIT_CODE%"=="0" echo Deployment failed. See the error above and artifacts\frontend-logs.
pause
exit /b %DEPLOY_EXIT_CODE%
