@echo off
rem Claude-run copy of make_release.bat (no prompts, no pause). Needs keystore.properties for segaden.
cd /d "%~dp0\.."
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
findstr /c:"segaden.jks" keystore.properties >nul || (echo keystore.properties is not set for segaden & exit /b 1)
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
keytool -printcert -jarfile "release\Mega Den 1.2.0.aab" | findstr /c:"SHA1" /c:"Owner"
dir "release\Mega Den 1.2.0.aab" | findstr /c:"aab"
git add -A >nul 2>&1
git commit -q -m "Mega Den 1.2.0 release build (Master System, Game Gear, SG-1000 + library upgrade)" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>" >nul 2>&1
echo.
git log -1 --oneline
echo DONE_RELEASE
exit /b 0
:fail
echo FAILED_RELEASE
exit /b 1
