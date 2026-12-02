@echo off
setlocal
pushd "%~dp0" || exit /b 1
chcp 65001 >nul
set "CHAT_HOME=%CD%"

set "CHAT_HOST=%~1"

call "%~dp0BuildWindows.bat"
if errorlevel 1 (
    echo Could not build the chat client.
    popd
    pause
    exit /b 1
)

powershell.exe -NoProfile -Command "$ErrorActionPreference = 'Stop'; Add-Type -LiteralPath ([IO.Path]::Combine($env:CHAT_HOME, 'windows\ChatConsole.cs')); exit ([ChatConsole]::Run($env:CHAT_HOME, $env:CHAT_HOST))"
set "CHAT_EXIT=%errorlevel%"
popd
pause
exit /b %CHAT_EXIT%
