# Device Connection Diagnostic Script

Write-Host "=== A/F YouTube Device Connection Diagnostic ===" -ForegroundColor Cyan
Write-Host ""

# Check ADB location
Write-Host "1. Checking ADB installation..." -ForegroundColor Yellow
$adbCmd = Get-Command adb -ErrorAction SilentlyContinue
if ($adbCmd) {
    $adbPath = $adbCmd.Source
    Write-Host "   ✓ ADB found in PATH: $adbPath" -ForegroundColor Green
} elseif ($env:ANDROID_HOME -and (Test-Path "$env:ANDROID_HOME\platform-tools\adb.exe")) {
    $adbPath = "$env:ANDROID_HOME\platform-tools\adb.exe"
    Write-Host "   ✓ ADB found in ANDROID_HOME: $adbPath" -ForegroundColor Green
} elseif (Test-Path "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe") {
    $adbPath = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    Write-Host "   ✓ ADB found at: $adbPath" -ForegroundColor Green
} elseif (Test-Path "C:\Users\vishwa\AppData\Local\Android\Sdk\platform-tools\adb.exe") {
    $adbPath = "C:\Users\vishwa\AppData\Local\Android\Sdk\platform-tools\adb.exe"
    Write-Host "   ✓ ADB found at: $adbPath" -ForegroundColor Green
} else {
    Write-Host "   ✗ ADB not found!" -ForegroundColor Red
    exit 1
}

# Check ADB version
Write-Host ""
Write-Host "2. Checking ADB version..." -ForegroundColor Yellow
& $adbPath version

# Kill and restart server
Write-Host ""
Write-Host "3. Restarting ADB server..." -ForegroundColor Yellow
& $adbPath kill-server
Start-Sleep -Seconds 1
& $adbPath start-server
Start-Sleep -Seconds 2

# Check for devices
Write-Host ""
Write-Host "4. Scanning for connected devices..." -ForegroundColor Yellow
$devices = & $adbPath devices
Write-Host $devices

# Parse device list
$deviceLines = $devices -split "`n" | Where-Object { $_ -match "^\S+\s+device$" }
if ($deviceLines.Count -gt 0) {
    Write-Host ""
    Write-Host "✓ Device(s) connected!" -ForegroundColor Green
    
    # Get device info
    Write-Host ""
    Write-Host "5. Device information:" -ForegroundColor Yellow
    & $adbPath shell getprop ro.product.model
    & $adbPath shell getprop ro.build.version.release
    & $adbPath shell getprop ro.build.version.sdk
} else {
    Write-Host ""
    Write-Host "✗ No devices detected!" -ForegroundColor Red
    Write-Host ""
    Write-Host "Troubleshooting steps:" -ForegroundColor Yellow
    Write-Host "  1. Check USB cable (must support data, not just charging)"
    Write-Host "  2. On phone: Enable 'USB Debugging' in Developer Options"
    Write-Host "  3. On phone: Change USB mode from 'Charging' to 'File Transfer'"
    Write-Host "  4. On phone: Check for 'Allow USB debugging?' popup and approve it"
    Write-Host "  5. Try a different USB port on your computer"
    Write-Host "  6. Try restarting your phone"
}

Write-Host ""
Write-Host "=== End of Diagnostic ===" -ForegroundColor Cyan
