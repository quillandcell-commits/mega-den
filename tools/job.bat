@echo off
set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
set "PATH=%JAVA_HOME%\bin;%PATH%"
call gradlew.bat :app:testFreemiumDebugUnitTest :app:testPaidDebugUnitTest :app:lintFreemiumDebug :app:lintPaidDebug :app:assemblePaidDebug :app:assembleFreemiumDebug :app:bundlePaidRelease --console=plain
if errorlevel 1 exit /b 1
git add -A
git commit -q -F .overnight\msg4.txt
echo commit-done %ERRORLEVEL%
git log --format="%%h %%ad %%s" --date=format:"%%H:%%M" > .overnight\gitlog.txt
type .overnight\gitlog.txt
