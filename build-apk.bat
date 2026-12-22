@echo off
setlocal
echo ============================================
echo   ImScan Android - Build APK (Windows 11)
echo   (c) iman.mn_
echo ============================================
echo.

where gradle >nul 2>nul
if %errorlevel%==0 (
    echo [1/2] Menjalankan Gradle assembleDebug...
    call gradle assembleDebug
    if %errorlevel% neq 0 (
        echo [ERROR] Build gagal. Periksa pesan error di atas.
        pause
        exit /b 1
    )
    echo.
    echo [2/2] Selesai! APK tersedia di:
    echo       app\build\outputs\apk\debug\app-debug.apk
    pause
    exit /b 0
)

echo [INFO] Perintah 'gradle' belum ditemukan di PATH.
echo        Silakan buka folder ini di Android Studio lalu klik:
echo        Build ^> Build Bundle(s) / APK(s) ^> Build APK(s)
echo.
echo        Atau push repo ini ke GitHub untuk build APK otomatis
echo        melalui GitHub Actions (.github/workflows/build-apk.yml).
pause
