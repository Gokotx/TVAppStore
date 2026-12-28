$sdkRoot = "$env:LOCALAPPDATA\Android\Sdk"
$emulator = "$sdkRoot\emulator\emulator.exe"
$adb = "$sdkRoot\platform-tools\adb.exe"
$apk = Join-Path $PSScriptRoot "..\android-app\app\build\outputs\apk\debug\app-debug.apk"
$avdName = "TVAppStore_TV_36"

Write-Host "Starting Android TV emulator: $avdName ..."
Start-Process -FilePath $emulator -ArgumentList "-avd", $avdName, "-gpu", "host", "-no-snapshot-load"

Write-Host "Waiting for emulator to boot..."
& $adb wait-for-device
while ((& $adb shell getprop sys.boot_completed 2>$null).Trim() -ne "1") {
    Start-Sleep -Seconds 2
}

if (Test-Path $apk) {
    Write-Host "Installing TVAppStore APK..."
    & $adb install -r $apk
    Write-Host "Launching TVAppStore..."
    & $adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
}
Write-Host "Done! Use arrow keys + Enter for D-pad remote control, Esc for Back."