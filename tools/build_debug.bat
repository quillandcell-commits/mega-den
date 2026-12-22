@echo off
cd /d "%~dp0\.."
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
call gradlew.bat :app:testPaidDebugUnitTest :app:assemblePaidDebug --console=plain
echo BUILD_EXIT %ERRORLEVEL%
