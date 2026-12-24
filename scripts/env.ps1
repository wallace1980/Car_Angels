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
