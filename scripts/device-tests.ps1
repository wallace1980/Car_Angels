# Runs the on-device tests on the Galaxy S25 emulator.
# Android removes the app afterwards, so the cars and models stored in the emulator are lost.
. "$PSScriptRoot\env.ps1"
& "$PSScriptRoot\start-emulator.ps1"
$env:ANDROID_SERIAL = Get-S25Serial
Invoke-Gradle ':app:connectedDebugAndroidTest'
