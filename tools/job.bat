@echo off
git add -A
git commit -m "Launch prep: DS Den listed, launch notes, $3.99 + 90-min trial listing notes, release script, store assets" -m "Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>" -m "Claude-Session: https://claude.ai/code/session_01E9u8Fgi8Hw8RPNjkBpGcUc"
git log --oneline -2
git status --short
