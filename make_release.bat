@echo off
title Mega Den - make the signed release
cd /d "%~dp0"
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "KS=D:\Keys\segaden.jks"
if exist keystore.properties findstr /c:"segaden.jks" keystore.properties >nul && goto build
echo.
if exist "%KS%" (
  echo Mega Den's Google Play upload key is D:\Keys\segaden.jks, made in Android Studio on Dec 19.
  echo Type the password you chose for it then.
) else (
  echo segaden.jks was not found in D:\Keys. Stop here and tell Claude.
  goto fail
)
echo.
set /p "PW=Password: "
if not exist "%KS%" (
  if not exist "D:\Keys" mkdir "D:\Keys"
  keytool -genkeypair -keystore "%KS%" -alias segaden -keyalg RSA -keysize 2048 -validity 10000 -storepass "%PW%" -keypass "%PW%" -dname "CN=Quill and Cell LLC, O=Quill and Cell LLC, L=Fishers, ST=Indiana, C=US"
  if errorlevel 1 goto fail
)
(echo storeFile=D:/Keys/segaden.jks& echo storePassword=%PW%& echo keyAlias=segaden& echo keyPassword=%PW%)> keystore.properties
set "PW="
cls
:build
echo Building the signed release (takes a few minutes)...
call gradlew.bat :app:testPaidDebugUnitTest :app:bundlePaidRelease --console=plain
if errorlevel 1 goto fail
if not exist release mkdir release
copy /y "app\build\outputs\bundle\paidRelease\app-paid-release.aab" "release\Mega Den 1.2.0.aab" >nul
jarsigner -verify "release\Mega Den 1.2.0.aab" 2>&1 | findstr /c:"jar verified" >nul
if errorlevel 1 goto fail
keytool -printcert -jarfile "release\Mega Den 1.2.0.aab" | findstr /c:"A2:3C:02:5B" >nul
if errorlevel 1 (echo. & echo This build is NOT signed with the key Google Play expects. & goto fail)
if errorlevel 1 goto fail
git add -A >nul 2>&1
git commit -q -m "Mega Den 1.2.0 release build (Master System, Game Gear, SG-1000 + library upgrade)" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>" >nul 2>&1
echo.
echo DONE: release\Mega Den 1.2.0.aab is signed and ready to upload.
start "" explorer release
pause
exit /b 0
:fail
echo.
echo Something went wrong. Take a screenshot of this window and send it to Claude.
pause
exit /b 1
