@echo off
chcp 65001 >nul
title TICKWIRE - snake server
cd /d "%~dp0..\..\"

if not exist "TickwireSnake.jar" (
  echo   TickwireSnake.jar not found. Run build.bat first.
  pause
  exit /b 1
)

set "JAVA="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA=%JAVA_HOME%\bin\java.exe"
if not defined JAVA set "JAVA=C:\Program Files\Java\jdk-25.0.5.0.3\bin\java.exe"
if not exist "%JAVA%" set "JAVA=java"

"%JAVA%" -cp "TickwireSnake.jar;TickwireCore.jar" tickwire.snake.SnakeServer --port=45800
echo.
echo   Snake server stopped.
pause
