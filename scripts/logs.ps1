# Shows the app's live log.
param([ValidateSet('Virtual', 'Usb')][string]$Target = 'Virtual')
. "$PSScriptRoot\env.ps1"
$serial = Get-TargetSerial $Target
$appPid = "$(& $Adb -s $serial shell pidof $AppId)".Trim()
if (-not $appPid) { throw 'Car Angels is not running.' }
& $Adb -s $serial logcat --pid=$appPid
