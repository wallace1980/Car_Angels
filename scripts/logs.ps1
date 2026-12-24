# Shows the app's live log.
. "$PSScriptRoot\env.ps1"
$serial = Get-S25Serial
if (-not $serial) { throw 'The Galaxy S25 emulator is not running.' }
$appPid = "$(& $Adb -s $serial shell pidof $AppId)".Trim()
if (-not $appPid) { throw 'Car Angels is not running.' }
& $Adb -s $serial logcat --pid=$appPid
