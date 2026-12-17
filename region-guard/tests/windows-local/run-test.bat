@echo off
setlocal
powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-test.ps1"
echo.
echo If there was an error, take a screenshot. Never use the test server for players.
pause
