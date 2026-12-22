@echo off
setlocal EnableExtensions
chcp 65001 >nul 2>&1
title Andromeda - Windows Dev Test

set "APP_DIR=C:\Andromeda-Test"
set "ANDROMEDA_LIVE_EXECUTABLE=%APP_DIR%\.andromeda-live-runtime\Andromeda Live Creators.exe"
set "LOG_FILE=%APP_DIR%\andromeda-dev.log"
set "HASH_FILE=%APP_DIR%\.deps-hash"
set "LAUNCH_ID_FILE=%APP_DIR%\.launch-id"
set "TMP_OUT=%TEMP%\andromeda-launch-%RANDOM%-%RANDOM%.tmp"

if not exist "%APP_DIR%" (
    echo [ERROR] Directory not found: %APP_DIR%
    pause
    exit /b 1
)

cd /d "%APP_DIR%"

REM Generate a unique launch ID so superseded runs close cleanly without pausing.
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command "[guid]::NewGuid().ToString('N')" > "%TMP_OUT%" 2>nul
set "RUN_ID="
if exist "%TMP_OUT%" set /p RUN_ID=<"%TMP_OUT%"
if exist "%TMP_OUT%" del /q "%TMP_OUT%" >nul 2>&1
if "%RUN_ID%"=="" set "RUN_ID=%RANDOM%-%RANDOM%"
> "%LAUNCH_ID_FILE%" echo %RUN_ID%

> "%LOG_FILE%" echo ========================================================================
>> "%LOG_FILE%" echo Andromeda Windows Dev Launch (%DATE% %TIME%) [Run %RUN_ID%]
>> "%LOG_FILE%" echo Working Directory: %APP_DIR%
>> "%LOG_FILE%" echo ========================================================================

echo ========================================================================
echo  Andromeda - Windows Dev Launch
echo  Log: %LOG_FILE%
echo ========================================================================

REM ------------------------------------------------------------------------
REM 1/4 Stop any previous Andromeda instance without touching system apps
REM     or killing the warm GradleDaemon (keeps incremental builds fast).
REM ------------------------------------------------------------------------
echo [1/4] Stopping previous Andromeda instance (if running)...
>> "%LOG_FILE%" echo [1/4] Stopping previous Andromeda instance (if running)...

taskkill /F /IM Andromeda.exe >nul 2>&1
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command "Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object { ($_.Name -eq 'java.exe' -or $_.Name -eq 'javaw.exe') -and $_.CommandLine -like '*dev.couchplay.desktop.MainKt*' } | ForEach-Object { $gp = Get-Process -Id $_.ProcessId -ErrorAction SilentlyContinue; if ($gp) { $null = $gp.CloseMainWindow(); Start-Sleep -Milliseconds 700; if (-not $gp.HasExited) { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue } } }; Start-Sleep -Milliseconds 400; Get-CimInstance Win32_Process -ErrorAction SilentlyContinue | Where-Object { $_.Name -eq 'java.exe' -and $_.CommandLine -like '*GradleWrapperMain*' -and $_.CommandLine -like '*:desktopApp:run*' -and $_.CommandLine -notlike '*GradleDaemon*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }" >> "%LOG_FILE%" 2>&1

REM Replace the staged helper only after the older JVM has released its files.
if exist "%APP_DIR%\LiveNext\Andromeda Live Creators.exe" (
    if exist "%ANDROMEDA_LIVE_EXECUTABLE%" rmdir /s /q "%APP_DIR%\.andromeda-live-runtime"
    ren "%APP_DIR%\LiveNext" .andromeda-live-runtime || goto fail
)

REM ------------------------------------------------------------------------
REM 2/4 Locate JDK 17+ (refreshing from registry so fresh installs work
REM     immediately even inside scheduled tasks).
REM ------------------------------------------------------------------------
echo [2/4] Locating JDK 17+...
>> "%LOG_FILE%" echo [2/4] Locating JDK 17+...

powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command "$found = $null; $check = { param($d) if ($d -and (Test-Path (Join-Path $d 'bin\javac.exe'))) { return (Resolve-Path $d).Path }; return $null }; $candidates = @(); if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }; foreach ($scope in @('User','Machine')) { $jh = [Environment]::GetEnvironmentVariable('JAVA_HOME', $scope); if ($jh) { $candidates += $jh } }; $regPath = ([Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')); foreach ($p in ($regPath -split ';')) { if ($p -and (Test-Path (Join-Path $p 'javac.exe'))) { $candidates += (Split-Path $p -Parent) } }; $globs = @('C:\Program Files\Eclipse Adoptium\jdk-17*','C:\Program Files\Microsoft\jdk-17*','C:\Program Files\Java\jdk-17*','C:\Program Files\Temurin\jdk-17*','C:\Program Files\Zulu\zulu-17*','C:\Program Files\Amazon Corretto\jdk17*',(Join-Path $env:USERPROFILE '.jdks\*17*'),'C:\Program Files\Eclipse Adoptium\jdk-*','C:\Program Files\Microsoft\jdk-*','C:\Program Files\Java\jdk-*','C:\Program Files\Temurin\jdk-*','C:\Program Files\Zulu\zulu-*','C:\Program Files\Amazon Corretto\jdk*',(Join-Path $env:USERPROFILE '.jdks\*'),'C:\Program Files\Android\Android Studio\jbr'); foreach ($g in $globs) { Get-Item $g -ErrorAction SilentlyContinue | Sort-Object Name -Descending | ForEach-Object { $candidates += $_.FullName } }; foreach ($c in $candidates) { $r = & $check $c; if ($r) { $found = $r; break } }; if ($found) { Write-Output $found }" > "%TMP_OUT%" 2>nul
set "DETECTED_JAVA_HOME="
if exist "%TMP_OUT%" set /p DETECTED_JAVA_HOME=<"%TMP_OUT%"
if exist "%TMP_OUT%" del /q "%TMP_OUT%" >nul 2>&1

if "%DETECTED_JAVA_HOME%"=="" (
    echo [ERROR] JDK 17 ^(javac.exe^) was not found on this Windows PC.
    echo         Install it once from PowerShell or Command Prompt:
    echo           winget install --id EclipseAdoptium.Temurin.17.JDK -e
    echo         Then re-run ./push-windows.sh from your Mac.
    >> "%LOG_FILE%" echo [ERROR] JDK 17 ^(javac.exe^) was not found on this Windows PC.
    >> "%LOG_FILE%" echo         Run once: winget install --id EclipseAdoptium.Temurin.17.JDK -e
    goto :fail
)

set "JAVA_HOME=%DETECTED_JAVA_HOME%"
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo       Using JAVA_HOME=%JAVA_HOME%
>> "%LOG_FILE%" echo       Using JAVA_HOME=%JAVA_HOME%

REM ------------------------------------------------------------------------
REM 3/4 Reuse locally installed libmpv-2.dll (if present) for video playback
REM ------------------------------------------------------------------------
set "DEV_MPV_DIR=%APP_DIR%\desktopApp\windows"
set "DEV_MPV_DLL=%DEV_MPV_DIR%\libmpv-2.dll"
if not exist "%DEV_MPV_DLL%" (
    if exist "%LOCALAPPDATA%\Programs\Andromeda\libmpv-2.dll" (
        if not exist "%DEV_MPV_DIR%" mkdir "%DEV_MPV_DIR%" >nul 2>&1
        copy /Y "%LOCALAPPDATA%\Programs\Andromeda\libmpv-2.dll" "%DEV_MPV_DLL%" >nul 2>&1
        if exist "%LOCALAPPDATA%\Programs\Andromeda\d3dcompiler_43.dll" copy /Y "%LOCALAPPDATA%\Programs\Andromeda\d3dcompiler_43.dll" "%DEV_MPV_DIR%\d3dcompiler_43.dll" >nul 2>&1
        echo       Linked libmpv-2.dll from installed Andromeda.
        >> "%LOG_FILE%" echo       Linked libmpv-2.dll from %LOCALAPPDATA%\Programs\Andromeda\libmpv-2.dll
    ) else if exist "C:\Program Files\Andromeda\libmpv-2.dll" (
        if not exist "%DEV_MPV_DIR%" mkdir "%DEV_MPV_DIR%" >nul 2>&1
        copy /Y "C:\Program Files\Andromeda\libmpv-2.dll" "%DEV_MPV_DLL%" >nul 2>&1
        if exist "C:\Program Files\Andromeda\d3dcompiler_43.dll" copy /Y "C:\Program Files\Andromeda\d3dcompiler_43.dll" "%DEV_MPV_DIR%\d3dcompiler_43.dll" >nul 2>&1
        echo       Linked libmpv-2.dll from C:\Program Files\Andromeda.
        >> "%LOG_FILE%" echo       Linked libmpv-2.dll from C:\Program Files\Andromeda\libmpv-2.dll
    ) else (
        echo [WARN] libmpv-2.dll not found in %DEV_MPV_DIR% or installed Andromeda folder.
        echo        UI will launch normally; place libmpv-2.dll in %DEV_MPV_DIR% for video playback.
        >> "%LOG_FILE%" echo [WARN] libmpv-2.dll not found; UI will still run.
    )
)

REM ------------------------------------------------------------------------
REM 4/4 Check Gradle build/dependency hash (.deps-hash) & launch desktopApp
REM ------------------------------------------------------------------------
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command "$files = @('build.gradle.kts','settings.gradle.kts','gradle.properties','gradle\wrapper\gradle-wrapper.properties','desktopApp\build.gradle.kts','shared\build.gradle.kts'); $sb = New-Object System.Text.StringBuilder; foreach ($f in $files) { if (Test-Path $f) { $h = (Get-FileHash -Path $f -Algorithm SHA256).Hash; $null = $sb.AppendLine($f + '=' + $h) } }; $bytes = [System.Text.Encoding]::UTF8.GetBytes($sb.ToString()); $sha = [System.Security.Cryptography.SHA256]::Create(); $hash = ([System.BitConverter]::ToString($sha.ComputeHash($bytes))).Replace('-','').ToLowerInvariant(); Write-Output $hash" > "%TMP_OUT%" 2>nul
set "CURRENT_DEPS_HASH="
if exist "%TMP_OUT%" set /p CURRENT_DEPS_HASH=<"%TMP_OUT%"
if exist "%TMP_OUT%" del /q "%TMP_OUT%" >nul 2>&1

set "SAVED_DEPS_HASH="
if exist "%HASH_FILE%" set /p SAVED_DEPS_HASH=<"%HASH_FILE%"

set "NEED_DEPS_SYNC=0"
if "%CURRENT_DEPS_HASH%"=="" set "NEED_DEPS_SYNC=1"
if not "%CURRENT_DEPS_HASH%"=="%SAVED_DEPS_HASH%" set "NEED_DEPS_SYNC=1"
if not exist "%APP_DIR%\desktopApp\build" set "NEED_DEPS_SYNC=1"

if "%NEED_DEPS_SYNC%"=="1" (
    echo [3/4] First run or Gradle dependencies changed - syncing dependencies...
    >> "%LOG_FILE%" echo [3/4] First run or Gradle dependencies changed - syncing dependencies...
    call "%APP_DIR%\gradlew.bat" :desktopApp:dependencies --configuration runtimeClasspath :desktopApp:prepareAppResources :desktopApp:classes --console=plain >> "%LOG_FILE%" 2>&1
    if errorlevel 1 goto :check_failure
    if not "%CURRENT_DEPS_HASH%"=="" > "%HASH_FILE%" echo %CURRENT_DEPS_HASH%
    set "USE_OFFLINE=0"
) else (
    echo [3/4] Dependencies up to date ^(.deps-hash matched^) - fast incremental mode.
    >> "%LOG_FILE%" echo [3/4] Dependencies up to date ^(.deps-hash matched^) - fast incremental mode.
    set "USE_OFFLINE=1"
)

echo [4/4] Launching Andromeda ^(:desktopApp:run^)...
>> "%LOG_FILE%" echo [4/4] Launching Andromeda ^(:desktopApp:run^)...

if "%USE_OFFLINE%"=="1" goto :launch_offline
call "%APP_DIR%\gradlew.bat" :desktopApp:run --console=plain >> "%LOG_FILE%" 2>&1
set "APP_EXIT=%ERRORLEVEL%"
goto :after_launch

:launch_offline
call "%APP_DIR%\gradlew.bat" :desktopApp:run --offline --console=plain >> "%LOG_FILE%" 2>&1
set "APP_EXIT=%ERRORLEVEL%"

:after_launch
if "%APP_EXIT%"=="0" goto :clean_exit

REM If a newer push-windows.sh relaunched Andromeda, close this superseded console quietly.
set "ACTIVE_RUN_ID="
if exist "%LAUNCH_ID_FILE%" set /p ACTIVE_RUN_ID=<"%LAUNCH_ID_FILE%"
if not "%ACTIVE_RUN_ID%"=="%RUN_ID%" goto :superseded_exit

REM Auto-fallback to online mode if an offline cache miss occurred.
if not "%USE_OFFLINE%"=="1" goto :check_failure
findstr /I /C:"offline mode" /C:"No cached version" "%LOG_FILE%" >nul 2>&1
if errorlevel 1 goto :check_failure

echo [WARN] Offline Gradle cache miss detected - retrying online...
>> "%LOG_FILE%" echo [WARN] Offline Gradle cache miss detected - retrying online...
call "%APP_DIR%\gradlew.bat" :desktopApp:run --console=plain >> "%LOG_FILE%" 2>&1
set "APP_EXIT=%ERRORLEVEL%"
if "%APP_EXIT%"=="0" goto :clean_exit
goto :check_failure

:clean_exit
>> "%LOG_FILE%" echo [INFO] Andromeda exited cleanly ^(code 0^).
exit /b 0

:superseded_exit
>> "%LOG_FILE%" echo [INFO] Superseded by newer launch %ACTIVE_RUN_ID%.
exit /b 0

:check_failure
set "ACTIVE_RUN_ID="
if exist "%LAUNCH_ID_FILE%" set /p ACTIVE_RUN_ID=<"%LAUNCH_ID_FILE%"
if not "%ACTIVE_RUN_ID%"=="%RUN_ID%" exit /b 0

:fail
echo.
echo ========================================================================
echo  [ERROR] Andromeda failed to start on Windows.
echo  Last 60 lines of %LOG_FILE%:
echo ========================================================================
powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -Command "if (Test-Path '%LOG_FILE%') { Get-Content -Path '%LOG_FILE%' -Tail 60 }"
echo ========================================================================
pause
exit /b 1
