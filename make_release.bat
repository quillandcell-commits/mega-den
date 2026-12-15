@echo off
title Mega Den - make the signed release
cd /d "%~dp0"
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
set "KS=D:\Keys\megaden.jks"
if exist "%KS%" if exist keystore.properties goto build
echo.
if exist "%KS%" (
  echo Mega Den's key already exists at D:\Keys\megaden.jks. Type its password.
) else (
  echo This creates Mega Den's release key at D:\Keys\megaden.jks.
  echo Pick a password: letters and numbers only, at least 8 characters.
  echo Write it down somewhere safe. If it is lost, updates can't be signed.
)
echo.
set /p "PW=Password: "
if not exist "%KS%" (
  if not exist "D:\Keys" mkdir "D:\Keys"
  keytool -genkeypair -keystore "%KS%" -alias megaden -keyalg RSA -keysize 2048 -validity 10000 -storepass "%PW%" -keypass "%PW%" -dname "CN=Quill and Cell LLC, O=Quill and Cell LLC, L=Fishers, ST=Indiana, C=US"
  if errorlevel 1 goto fail
)
(echo storeFile=D:/Keys/megaden.jks& echo storePassword=%PW%& echo keyAlias=megaden& echo keyPassword=%PW%)> keystore.properties
set "PW="
cls
:build
echo Building the signed release (takes a few minutes)...
call gradlew.bat :app:testPaidDebugUnitTest :app:bundlePaidRelease --console=plain
if errorlevel 1 goto fail
if not exist release mkdir release
copy /y "app\build\outputs\bundle\paidRelease\app-paid-release.aab" "release\Mega Den 1.0.1.aab" >nul
jarsigner -verify "release\Mega Den 1.0.1.aab" 2>&1 | findstr /c:"jar verified" >nul
if errorlevel 1 goto fail
git add -A >nul 2>&1
git commit -q -m "Mega Den 1.0.1 release build (launch prep: DS Den listed, launch notes, store assets, release script)" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>" >nul 2>&1
echo.
echo DONE: release\Mega Den 1.0.1.aab is signed and ready to upload.
start "" explorer release
pause
exit /b 0
:fail
echo.
echo Something went wrong. Take a screenshot of this window and send it to Claude.
pause
exit /b 1
