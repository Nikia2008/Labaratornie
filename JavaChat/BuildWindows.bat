@echo off
setlocal
pushd "%~dp0" || exit /b 1

where javac >nul 2>nul
if errorlevel 1 (
    echo javac was not found. Install JDK 17 or newer and add its bin folder to PATH.
    popd
    exit /b 1
)

if not exist "build\." (
    mkdir "build"
    if errorlevel 1 (
        popd
        exit /b 1
    )
)

javac --release 17 -encoding UTF-8 -d build "src\ChatServer.java" "src\ChatClient.java" "src\ChatGames.java" "src\NickColor.java"
set "CHAT_EXIT=%errorlevel%"
popd
exit /b %CHAT_EXIT%
