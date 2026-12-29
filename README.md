java: jdk.java.net/27
bat:
@echo off
@echo off
cd /d "%~dp0"
taskkill /F /IM java.exe /T >nul 2>&1
taskkill /F /IM javaw.exe /T >nul 2>&1

cd /d "%~dp0"
if exist build rmdir /s /q build
mkdir build\classes

echo 1. Kompilacja Twojego kodu...
"C:\Program Files\Java\jdk-27\bin\javac.exe" -cp "lib/*" -d build\classes src\*.java
if %errorlevel% neq 0 pause & exit /b

echo 2. Rozpakowywanie bibliotek LWJGL do build\classes...
cd build\classes
for %%f in ("..\..\lib\*.jar") do (
    "C:\Program Files\Java\jdk-27\bin\jar.exe" xf "%%f"
)
if exist META-INF rmdir /s /q META-INF

echo 3. Ponowne kopiowanie Twoich klas (zeby nic ich nie nadpisalo)...
cd ..\..
"C:\Program Files\Java\jdk-27\bin\javac.exe" -cp "lib/*" -d build\classes src\*.java

echo 4. Pakowanie gotowego MineSraft.jar...
echo Main-Class: Main> build\manifest.txt
"C:\Program Files\Java\jdk-27\bin\jar.exe" cfm MineSraft.jar build\manifest.txt -C build\classes .

echo Gotowe! Plik MineSraft.jar jest kompletny i samodzielny!
pause
wszystkie C:\Program Files\Java\jdk-27\bin to moją ścieżka javy 27.
