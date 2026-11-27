@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion
title TICKWIRE - build
cd /d "%~dp0"

set "JDK="
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\javac.exe" set "JDK=%JAVA_HOME%\bin\"
if not defined JDK for /f "delims=" %%j in ('where javac 2^>nul') do if not defined JDK set "JDK=%%~dpj"
if not defined JDK if exist "C:\Program Files\Java\jdk-25.0.5.0.3\bin\javac.exe" set "JDK=C:\Program Files\Java\jdk-25.0.5.0.3\bin\"
if not defined JDK (
  echo   JDK with javac not found. Install JDK 21+ and set JAVA_HOME.
  pause
  exit /b 1
)
set "MAJOR=21"
for /f "tokens=2 delims==" %%v in ('"%JDK%javac.exe" -version 2^>^&1 ^| findstr /r "[0-9][0-9]*"') do set "JV=%%v"
for /f "tokens=1-3 delims=." %%a in ('"%JDK%javac.exe" -version 2^>^&1') do (
  for %%x in (%%a %%b %%c) do (
    echo %%x| findstr /r "^[0-9][0-9]*$" >nul && set "MAJOR=%%x"
  )
)
set "EXTRA_CP="
if exist "lib\*.jar" set "EXTRA_CP=lib\*;"

echo   JDK !MAJOR! found.
echo.
echo   [1/6] Compiling TickwireCore engine...
if exist "out\engine" rmdir /s /q "out\engine"
mkdir "out\engine" 2>nul
> "%TEMP%\tickwirecore_sources.txt" (
  for /f "delims=" %%f in ('dir /s /b engine\src\main\java\*.java 2^>nul') do (
    set "F=%%f"
    echo "!F:\=/!"
  )
)
"%JDK%javac.exe" --release !MAJOR! -encoding UTF-8 -cp "!EXTRA_CP!" -d "out\engine" @"%TEMP%\tickwirecore_sources.txt"
if errorlevel 1 goto :fail

echo   [2/6] Compiling the snake game...
if exist "out\snake" rmdir /s /q "out\snake"
mkdir "out\snake" 2>nul
> "%TEMP%\snake_sources.txt" (
  for /f "delims=" %%f in ('dir /s /b examples\snake\src\main\java\*.java 2^>nul') do (
    set "F=%%f"
    echo "!F:\=/!"
  )
)
"%JDK%javac.exe" --release !MAJOR! -encoding UTF-8 -cp "out\engine;!EXTRA_CP!" -d "out\snake" @"%TEMP%\snake_sources.txt"
if errorlevel 1 goto :fail

echo   [3/6] Compiling the chess game...
if exist "out\chess" rmdir /s /q "out\chess"
mkdir "out\chess" 2>nul
> "%TEMP%\chess_sources.txt" (
  for /f "delims=" %%f in ('dir /s /b examples\chess\src\main\java\*.java 2^>nul') do (
    set "F=%%f"
    echo "!F:\=/!"
  )
)
"%JDK%javac.exe" --release !MAJOR! -encoding UTF-8 -cp "out\engine;!EXTRA_CP!" -d "out\chess" @"%TEMP%\chess_sources.txt"
if errorlevel 1 goto :fail

echo   [4/6] Building TickwireCore.jar...
del /q "TickwireCore.jar" 2>nul
"%JDK%jar.exe" --create --file "TickwireCore.jar" -C "out\engine" .
if errorlevel 1 goto :fail

echo   [5/6] Building TickwireSnake.jar...
del /q "TickwireSnake.jar" 2>nul
"%JDK%jar.exe" --create --file "TickwireSnake.jar" --manifest "manifest-tickwire-snake.txt" -C "out\snake" .
if errorlevel 1 goto :fail

echo   [6/6] Building TickwireChess.jar...
del /q "TickwireChess.jar" 2>nul
"%JDK%jar.exe" --create --file "TickwireChess.jar" --manifest "manifest-tickwire-chess.txt" -C "out\chess" .
if errorlevel 1 goto :fail

echo.
echo   Done: TickwireCore.jar (engine)
echo         TickwireSnake.jar (snake client + server)
echo         TickwireChess.jar (chess client + server)
echo   Run: examples\snake\play.bat / examples\chess\play.bat
echo   Server: examples\snake\server.bat / examples\chess\server.bat
echo.
pause
exit /b 0

:fail
echo.
echo   Build failed.
pause
exit /b 1
