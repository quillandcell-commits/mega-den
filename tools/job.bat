@echo off
git add -A
git commit -q -F .overnight\msg3.txt
echo commit-done %ERRORLEVEL%
git log --oneline -5
