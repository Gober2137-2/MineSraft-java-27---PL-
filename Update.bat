@echo off
cd /d "%~dp0"
set "git=/Gober2137-2/MineSraft-java-27---PL-"

echo Zamykanie uruchomionej gry przed aktualizacja...
taskkill /F /IM java.exe /T >nul 2>&1
taskkill /F /IM javaw.exe /T >nul 2>&1

echo Pobieranie wszystkich plikow .java z GitHuba (%git%)...
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$ErrorActionPreference = 'Stop';" ^
  "$repo = $env:git.Trim('/');" ^
  "$api = 'https://github.com' + $repo + '/git/trees/main?recursive=1';" ^
  "$headers = @{ 'User-Agent' = 'MineSraft-Updater' };" ^
  "$tree = (Invoke-RestMethod -Uri $api -Headers $headers).tree;" ^
  "$files = $tree | Where-Object { $_.type -eq 'blob' -and $_.path -like '*.java' };" ^
  "if (-not $files) { Write-Host 'Nie znaleziono zadnych plikow .java w repozytorium.'; exit 0 };" ^
  "foreach ($f in $files) {" ^
  "  $fileName = Split-Path $f.path -Leaf;" ^
  "  $rawUrl = 'https://githubusercontent.com' + $repo + '/main/' + ($f.path -replace ' ', '%%20');" ^
  "  Write-Host ('Pobieranie: ' + $f.path + ' -> ' + $fileName);" ^
  "  Invoke-WebRequest -Uri $rawUrl -OutFile $fileName -Headers $headers;" ^
  "}"

if %errorlevel% neq 0 (
    echo Wystapil blad podczas pobierania! Sprawdz polaczenie z internetem.
    pause
    exit /b
)

echo.
echo Gotowe! Wszystkie pliki .java zostaly pobrane do biezacego folderu!
pause
