# Release smoke test. Builds the locally signed release APK, installs it on emulator-5554, launches it,
# checks process, logcat and scan screen. Writes e2e-artifacts/release-<timestamp>/release-report.json and a screenshot.
# The emulator must run. The script never uses another device.
$ErrorActionPreference = 'Continue'
$root = Split-Path $PSScriptRoot -Parent
$sdk = 'C:\Android\sdk'
$adb = "$sdk\platform-tools\adb.exe"
$serial = 'emulator-5554'
$pkg = 'dev.lalogo.priceverter'
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
$env:ANDROID_HOME = $sdk
if (-not (& $adb devices | Select-String "^$serial\s+device$")) { throw "$serial is not running." }

Push-Location $root
try { & "$root\gradlew.bat" :app:assembleRelease -PlocalReleaseSign=true; if ($LASTEXITCODE) { throw 'assembleRelease failed.' } } finally { Pop-Location }
$apk = "$root\app\build\outputs\apk\release\app-release.apk"
$out = Join-Path $root ("e2e-artifacts\release-" + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -ItemType Directory -Force $out *> $null

$checks = [ordered]@{}
# Static checks on the APK content.
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead($apk)
try {
    $names = $zip.Entries.FullName
    $checks.seedInApk = [bool]($names -contains 'assets/rates-seed.json')
    $checks.mlkitModelsInApk = [bool]($names | Where-Object { $_ -like 'assets/mlkit-google-ocr-models/*' })
    $checks.noTestImagesInApk = -not [bool]($names | Where-Object { $_ -like 'assets/testimages/*' })
} finally { $zip.Dispose() }
# AssetFrameSource must not be defined in the dex (the name stays only as a string constant).
$defined = & "$sdk\cmdline-tools\latest\bin\apkanalyzer.bat" dex packages --defined-only $apk
$checks.debugClassAbsent = -not [bool]($defined | Select-String 'camera\.AssetFrameSource')
$mapping = Join-Path $root 'app\build\outputs\mapping\release\mapping.txt'
$minified = (Test-Path $mapping) -and ((Get-Item $mapping).Length -gt 0)
$checks.minified = $minified

# Device checks.
& $adb -s $serial uninstall $pkg *> $null
try {
    $install = & $adb -s $serial install -r $apk 2>&1
    $checks.installed = [bool]($install | Select-String 'Success')
    & $adb -s $serial shell pm grant $pkg android.permission.CAMERA
    & $adb -s $serial shell input keyevent 82
    & $adb -s $serial logcat -c
    & $adb -s $serial shell am start -W -n "$pkg/dev.lalogo.lensfx.MainActivity" *> $null
    Start-Sleep -Seconds 12
    $checks.processAlive = [bool](& $adb -s $serial shell pidof $pkg)
    # Other apps may run on the emulator. Check only the lines of the app process, and fatal blocks of this package.
    $appPid = (& $adb -s $serial shell pidof $pkg | Out-String).Trim()
    $all = & $adb -s $serial logcat -d
    $log = if ($appPid) { & $adb -s $serial logcat -d --pid=$appPid } else { $all }
    $bad = $log | Select-String -Pattern 'FATAL EXCEPTION', 'AndroidRuntime', 'ClassNotFound', 'NoSuchMethod' | ForEach-Object { $_.Line }
    # Keep only crash lines of this app: FATAL EXCEPTION blocks print "Process: <pkg>".
    $fatalOurs = [bool]($all | Select-String "Process: $pkg")
    $checks.noCrashInLogcat = (-not $fatalOurs) -and (-not $bad)
    # Silent failures: ML Kit registrars log a warning and the scan panel shows an error text.
    $checks.noComponentWarnings = -not [bool]($log | Select-String 'Could not instantiate|NoSuchMethodException')
    $log | Out-File -Encoding utf8 "$out\logcat.txt"
    & $adb -s $serial shell uiautomator dump /sdcard/ui.xml *> $null
    & $adb -s $serial pull /sdcard/ui.xml "$out\ui.xml" *> $null
    $ui = if (Test-Path "$out\ui.xml") { Get-Content "$out\ui.xml" -Raw } else { '' }
    $checks.noPanelError = $ui -notmatch 'Error:'
    $checks.scanScreenShown = $ui -match 'settings_button' -or $ui -match 'content-desc="Settings"'
    & $adb -s $serial shell screencap -p /sdcard/release.png
    & $adb -s $serial pull /sdcard/release.png "$out\release.png" *> $null
} finally {
    & $adb -s $serial uninstall $pkg *> $null
}

$ok = -not ($checks.Values -contains $false)
[ordered]@{
    timestamp = (Get-Date -Format 'o')
    device = $serial
    apk = $apk
    apkSizeBytes = (Get-Item $apk).Length
    minified = $minified
    checks = $checks
    passed = $ok
} | ConvertTo-Json -Depth 4 | Out-File -Encoding utf8 "$out\release-report.json"
Write-Host "Artifacts: $out"
Write-Host ("Result: " + $(if ($ok) { 'PASS' } else { 'FAIL' }))
exit $(if ($ok) { 0 } else { 1 })
