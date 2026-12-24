# Builds the app, installs it on the Galaxy S25 emulator and opens it.
. "$PSScriptRoot\env.ps1"
& "$PSScriptRoot\start-emulator.ps1"
$serial = Get-S25Serial
$env:ANDROID_SERIAL = $serial
Invoke-Gradle ':app:installDebug'
& $Adb -s $serial shell am start -n "$AppId/.MainActivity"
