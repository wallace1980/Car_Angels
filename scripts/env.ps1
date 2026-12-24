# Shared by the other scripts. Finds the Android SDK and a JDK without needing any system-wide setup.
$ErrorActionPreference = 'Stop'
$Root = Split-Path $PSScriptRoot -Parent
$AppId = 'com.carangels.app'
$AvdName = 'Galaxy_S25'

function Find-AndroidSdk {
    $candidates = @($env:ANDROID_HOME, "$env:LOCALAPPDATA\Android\Sdk")
    foreach ($path in $candidates) { if ($path -and (Test-Path "$path\platform-tools\adb.exe")) { return $path } }
    throw 'Android SDK not found. Install Android Studio, or set ANDROID_HOME.'
}

function Find-Jdk {
    $studio = (Get-ItemProperty 'HKLM:\SOFTWARE\Android Studio' -ErrorAction SilentlyContinue).Path
    $candidates = @()
    if ($studio) { $candidates += "$studio\jbr" }
    $candidates += "$env:ProgramFiles\Android\Android Studio\jbr"
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    foreach ($path in $candidates) { if (Test-Path "$path\bin\java.exe") { return $path } }
    throw 'No JDK found. Install Android Studio, or set JAVA_HOME to a JDK 17 or newer.'
}

$Sdk = Find-AndroidSdk
$env:ANDROID_HOME = $Sdk
$env:JAVA_HOME = Find-Jdk
$Adb = "$Sdk\platform-tools\adb.exe"
$Emulator = "$Sdk\emulator\emulator.exe"

function Invoke-Gradle {
    Push-Location $Root
    try { & "$Root\gradlew.bat" @args } finally { Pop-Location }
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed (exit code $LASTEXITCODE)." }
}

# Serial number of the running Galaxy_S25 emulator, or nothing.
function Get-S25Serial {
    foreach ($line in (& $Adb devices)) {
        if ($line -match '^(emulator-\d+)\s+device') {
            $serial = $Matches[1]
            $name = & $Adb -s $serial shell getprop ro.boot.qemu.avd_name
            if ("$name".Trim() -eq $AvdName) { return $serial }
        }
    }
}

# Real phones connected by USB, with their adb state: device, unauthorized or offline.
function Get-UsbPhones {
    foreach ($line in (& $Adb devices)) {
        if ($line -match '^(\S+)\s+(device|unauthorized|offline)$' -and $Matches[1] -notlike 'emulator-*') {
            [pscustomobject]@{ Serial = $Matches[1]; State = $Matches[2] }
        }
    }
}

# Serial number of the one USB phone that is ready, or an error that says what to do.
function Get-UsbSerial {
    $phones = @(Get-UsbPhones)
    $ready = @($phones | Where-Object State -eq 'device')
    if ($ready.Count -eq 1) { return $ready[0].Serial }
    if ($ready.Count -gt 1) { throw 'More than one phone is connected by USB. Leave only one plugged in.' }
    if (@($phones | Where-Object State -eq 'unauthorized').Count) {
        throw 'The phone is waiting for permission. Unlock it and tap Allow under "Allow USB debugging?", then try again.'
    }
    if ($phones.Count) { throw 'The phone does not answer. Unplug it, plug it in again and unlock it.' }
    throw @"
No USB phone found. On the Galaxy:
  1. Settings > About phone > Software information: tap Build number 7 times.
  2. Settings > Developer options: turn on USB debugging.
     If it is greyed out, turn off Settings > Security and privacy > Auto Blocker.
  3. Plug in a USB cable that carries data, unlock the phone and tap Allow.
If Windows still does not see it, install the Samsung USB driver:
  https://developer.samsung.com/android-usb-driver
"@
}

function Get-TargetSerial([string]$Target) {
    if ($Target -eq 'Usb') { return Get-UsbSerial }
    $serial = Get-S25Serial
    if (-not $serial) { throw 'The virtual Galaxy S25 is not running.' }
    return $serial
}
