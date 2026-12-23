# Mega Den test/screenshot runner v2 (per-command timeouts; 'serial X' picks the device): reads steps.txt, logs to store-assets\screenshots\raw\log.txt
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$proj = (Resolve-Path (Join-Path $here '..\..')).Path
$raw = Join-Path $proj 'store-assets\screenshots\raw'
New-Item -ItemType Directory -Force $raw | Out-Null
New-Item -ItemType Directory -Force (Join-Path $here 'backup') | Out-Null
$log = Join-Path $raw 'log2.txt'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
"=== run $(Get-Date) ===" | Out-File $log -Encoding utf8
function L($s) { "$s" | Out-File $log -Append -Encoding utf8 }
$script:serial = 'emulator-5554'
function Q($a) { ($a | ForEach-Object { if ($_ -match '[\s"&|<>]') { '"' + ($_ -replace '"','\"') + '"' } else { $_ } }) -join ' ' }
function RunAdb($argList, $secs) {
  $o = [IO.Path]::GetTempFileName(); $e = [IO.Path]::GetTempFileName()
  $p = Start-Process -FilePath $adb -ArgumentList (Q $argList) -NoNewWindow -PassThru -RedirectStandardOutput $o -RedirectStandardError $e
  if (-not $p.WaitForExit($secs * 1000)) { try { $p.Kill() } catch {} ; L "TIMEOUT after $secs s: $(Q $argList)" }
  Get-Content $o -ErrorAction SilentlyContinue | ForEach-Object { L $_ }
  Get-Content $e -ErrorAction SilentlyContinue | ForEach-Object { L $_ }
  Remove-Item $o,$e -ErrorAction SilentlyContinue
}
function A { RunAdb (@('-s', $script:serial) + $args) 60 }
RunAdb @('devices') 20
$abort = $false
foreach ($line in Get-Content (Join-Path $here 'steps2.txt')) {
  $t = $line.Trim()
  if ($t -eq '' -or $t.StartsWith('#')) { continue }
  $sp = $t.IndexOf(' ')
  if ($sp -lt 0) { $cmd = $t; $rest = '' } else { $cmd = $t.Substring(0, $sp); $rest = $t.Substring($sp + 1) }
  L "> $t"
  switch ($cmd) {
    'serial' { $script:serial = $rest; A shell mkdir -p /sdcard/mdshoot }
    'probe' { foreach ($s in ($rest -split ' ')) { L "--- $s"; RunAdb @('-s',$s,'emu','avd','name') 15; RunAdb @('-s',$s,'shell','getprop sys.boot_completed; pm list packages quillandcell; dumpsys package com.quillandcell.megaden | grep -E \"versionCode|versionName\"') 20 } }
    'cmd' { $o = Join-Path $raw 'cmd_out2.txt'; Push-Location $proj; & cmd.exe /c ('"' + (Join-Path $proj $rest) + '" > "' + $o + '" 2>&1'); L "cmd exit $LASTEXITCODE"; Pop-Location }
    'install' { A install -r (Join-Path $proj $rest) }
    'sh'   { A shell $rest }
    'wait' { Start-Sleep -Milliseconds ([int]([double]$rest * 1000)) }
    'shot' { A shell screencap -p "/data/local/tmp/$rest.png"; A pull "/data/local/tmp/$rest.png" (Join-Path $raw "$rest.png"); A shell rm "/data/local/tmp/$rest.png" }
    'dump' { A shell uiautomator dump "/sdcard/mdshoot/$rest.xml"; A pull "/sdcard/mdshoot/$rest.xml" (Join-Path $raw "$rest.xml") }
    'pull' { $p = $rest.Split('|'); A pull $p[0].Trim() (Join-Path $proj $p[1].Trim()) }
    'push' { $p = $rest.Split('|'); A push (Join-Path $proj $p[0].Trim()) $p[1].Trim() }
    { $_ -eq 'tapt' -or $_ -eq 'tapo' } {
      A shell uiautomator dump /sdcard/mdshoot/_t.xml
      $tx = Join-Path $raw '_t.xml'
      A pull /sdcard/mdshoot/_t.xml $tx
      [xml]$doc = Get-Content $tx -Encoding UTF8
      $n = $doc.SelectNodes('//node') | Where-Object { $_.text -eq $rest -or $_.'content-desc' -eq $rest } | Select-Object -First 1
      if ($n -eq $null) { $n = $doc.SelectNodes('//node') | Where-Object { $_.text -like "$rest*" } | Select-Object -First 1 }
      if ($n -eq $null) { if ($cmd -eq 'tapo') { L "skip: not found: $rest" } else { L "ABORT: text not found: $rest"; $abort = $true } }
      else {
        $m = [regex]::Match($n.bounds, '\[(\d+),(\d+)\]\[(\d+),(\d+)\]')
        $x = [int](([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2); $y = [int](([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2)
        L "tap '$rest' at $x $y"; A shell input tap $x $y
      }
    }
    'need' {
      $p = $rest.Split('|'); $f = Join-Path $proj $p[0].Trim(); $min = [long]$p[1]
      if ((Test-Path $f) -and ((Get-Item $f).Length -ge $min)) { L "ok: $((Get-Item $f).Length) bytes" }
      else { L "ABORT: $f missing or smaller than $min bytes"; $abort = $true }
    }
  }
  if ($abort) { break }
}
L "=== done $(Get-Date) ==="
