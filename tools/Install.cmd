@echo off
setlocal
cd /d "%~dp0"
powershell.exe -NoLogo -NoProfile -STA -ExecutionPolicy Bypass -File "%~dp0Astralume.ps1" -Mode Install
set "rc=%errorlevel%"
pause
exit /b %rc%
