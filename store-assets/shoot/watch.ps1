# Watcher: runs run2.ps1 each time go.flag appears; stops when stop.flag appears (or after 6 hours)
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$end = (Get-Date).AddHours(6)
"WATCHING $(Get-Date)" | Out-File (Join-Path $here 'watch.status') -Encoding ascii
while ((Get-Date) -lt $end) {
  if (Test-Path (Join-Path $here 'stop.flag')) { Remove-Item (Join-Path $here 'stop.flag'); break }
  $go = Join-Path $here 'go.flag'
  if (Test-Path $go) {
    Remove-Item $go
    "RUNNING" | Out-File (Join-Path $here 'run2.status') -Encoding ascii
    & powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $here 'run2.ps1')
    "DONE $(Get-Date -Format o)" | Out-File (Join-Path $here 'run2.status') -Encoding ascii
  }
  Start-Sleep -Milliseconds 1500
}
"STOPPED $(Get-Date)" | Out-File (Join-Path $here 'watch.status') -Encoding ascii
