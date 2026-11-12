# One command E2E run. Starts the emulator if needed, runs the tests, pulls artifacts. -Class runs one test class only.
param([string]$Class)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$sdk = 'C:\Android\sdk'
$adb = "$sdk\platform-tools\adb.exe"
$avd = 'passandroid_api37'
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
$env:ANDROID_HOME = $sdk

function Get-Emulator { $m = & $adb devices | Select-String '^(emulator-\d+)\s+device$' | Select-Object -First 1; if ($m) { $m.Matches[0].Groups[1].Value } }

$serial = Get-Emulator
if (-not $serial) {
    # Cold boot with the software GPU: the host Vulkan path stops the boot on this machine. Never a physical phone.
    Start-Process "$sdk\emulator\emulator.exe" -ArgumentList '-avd', $avd, '-no-snapshot-load', '-no-snapshot-save', '-no-boot-anim', '-no-window', '-no-audio', '-gpu', 'swiftshader_indirect' -WindowStyle Hidden
    $end = (Get-Date).AddMinutes(8)
    while (-not $serial -and (Get-Date) -lt $end) { Start-Sleep 3; $serial = Get-Emulator }
    if (-not $serial) { throw 'Emulator did not appear.' }
}
& $adb -s $serial wait-for-device
$end = (Get-Date).AddMinutes(8)
while ((& $adb -s $serial shell getprop sys.boot_completed).Trim() -ne '1') {
    if ((Get-Date) -gt $end) { throw 'Boot timeout.' }
    Start-Sleep 3
}
& $adb -s $serial shell input keyevent 82
& $adb -s $serial shell settings put global window_animation_scale 0
& $adb -s $serial shell settings put global transition_animation_scale 0
& $adb -s $serial shell settings put global animator_duration_scale 0

$env:ANDROID_SERIAL = $serial
Push-Location $root
$only = @(if ($Class) { "-Pandroid.testInstrumentationRunnerArguments.class=$Class" })
try { & "$root\gradlew.bat" connectedDebugAndroidTest @only; $code = $LASTEXITCODE } finally { Pop-Location }

$out = Join-Path $root ("e2e-artifacts\" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Force $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-parse/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-fx/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-scan/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-settings/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-a11y/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-real/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-calc/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-bargain/. $out | Out-Null
& $adb -s $serial pull /data/local/tmp/lensfx-e2e-history/. $out | Out-Null
Write-Host "Artifacts: $out"
exit $code
