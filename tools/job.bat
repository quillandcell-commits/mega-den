@echo off
cd /d "%~dp0\.."
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
echo === build %DATE% %TIME%
call gradlew.bat :app:testPaidDebugUnitTest :app:assemblePaidDebug --console=plain
echo BUILD_EXIT %ERRORLEVEL%
"%ADB%" devices
"%ADB%" -s emulator-5554 shell getprop sys.boot_completed
"%ADB%" -s emulator-5554 shell dumpsys package com.quillandcell.megaden | findstr /c:"versionName" /c:"versionCode"
"%ADB%" -s emulator-5554 shell pm list packages quillandcell
"%ADB%" -s emulator-5554 shell "run-as com.quillandcell.megaden ls -la databases shared_prefs files" 
"%ADB%" -s emulator-5554 shell "run-as com.quillandcell.megaden cat shared_prefs/settings.xml"
"%ADB%" -s emulator-5554 shell "ls -la /sdcard /sdcard/Download /sdcard/mdshoot 2>&1"
"%ADB%" -s emulator-5554 shell "run-as com.quillandcell.megaden cat databases/den.db" > .claude_tmp\test\den.db
dir app\build\outputs\apk\paid\debug
echo === end %DATE% %TIME%
