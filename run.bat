@echo off
cd /d "%~dp0"
if not exist bin mkdir bin

"C:\Program Files\Java\jdk-27\bin\javac.exe" -cp "lib/*" -d bin src\*.java
if %errorlevel% neq 0 pause & exit /b

"C:\Program Files\Java\jdk-27\bin\java.exe" --enable-native-access=ALL-UNNAMED --sun-misc-unsafe-memory-access=allow -cp "bin;lib/*" Main
pause
