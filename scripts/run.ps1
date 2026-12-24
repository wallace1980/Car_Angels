# Builds the app, installs it and opens it.
#   run.ps1                  on the virtual Galaxy S25 (started if needed)
#   run.ps1 -Target Usb      on the phone connected by USB
param([ValidateSet('Virtual', 'Usb')][string]$Target = 'Virtual')
. "$PSScriptRoot\env.ps1"
if ($Target -eq 'Virtual') { & "$PSScriptRoot\start-emulator.ps1" }
$serial = Get-TargetSerial $Target
Write-Host "Installing on $(& $Adb -s $serial shell getprop ro.product.model) ($serial)..."
$env:ANDROID_SERIAL = $serial
Invoke-Gradle ':app:installDebug'
& $Adb -s $serial shell am start -n "$AppId/.MainActivity"
