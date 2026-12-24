# Starts the Galaxy_S25 emulator (creating it the first time) and waits until Android is ready.
. "$PSScriptRoot\env.ps1"
& "$PSScriptRoot\create-emulator.ps1"

if (-not (Get-S25Serial)) {
    Write-Host 'Starting the Galaxy S25 emulator...'
    Start-Process $Emulator -ArgumentList '-avd', $AvdName, '-no-boot-anim' -WindowStyle Hidden
}
$deadline = (Get-Date).AddMinutes(5)
while ($true) {
    $serial = Get-S25Serial
    if ($serial -and "$(& $Adb -s $serial shell getprop sys.boot_completed)".Trim() -eq '1') { break }
    if ((Get-Date) -gt $deadline) { throw 'The emulator did not finish starting within 5 minutes.' }
    Start-Sleep -Seconds 2
}
Write-Host "Galaxy S25 emulator is ready ($serial)."
