@echo off
chcp 65001 >nul

rem ====== KONFIG ======
set URL=https://raw.githubusercontent.com/Modegrati/rexai/main/RexAI.java
set TARGET=%TEMP%\RexAI.java

rem ====== DOWNLOAD ======
curl.exe -fsL "%URL%" -o "%TARGET%"

if not exist "%TARGET%" (
    echo [GAGAL] Gak bisa download. Cek koneksi / nama repo di dalam rexai.bat
    pause
    exit /b 1
)

rem ====== JALANIN AI ======
java "-Dfile.encoding=UTF-8" "%TARGET%"

rem ====== BERSIH-BERSIHAN: HAPUS SEMUA JEJAK ======
del "%TARGET%" >nul 2>&1
del "%~f0" >nul 2>&1
exit