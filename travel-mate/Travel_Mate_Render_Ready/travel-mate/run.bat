@echo off
cd /d "%~dp0"
where javac >nul 2>nul
if errorlevel 1 (
  echo Java JDK not found. Install a JDK 17 or newer and try again.
  pause
  exit /b 1
)
javac Main.java
if errorlevel 1 (
  echo Compilation failed. Please check the error above.
  pause
  exit /b 1
)
java Main
pause
