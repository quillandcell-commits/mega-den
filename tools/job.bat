@echo off
del /f .git\index.lock
git add -A
echo add-done %ERRORLEVEL%
git commit -q -F .overnight\msg2.txt
echo commit-done %ERRORLEVEL%
git log --oneline -3
git status --short | find /c /v ""
