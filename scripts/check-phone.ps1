# Checks that the phone on USB is ready for Car Angels.
. "$PSScriptRoot\env.ps1"
$serial = Get-UsbSerial
function Get-Prop([string]$Name) { "$(& $Adb -s $serial shell getprop $Name)".Trim() }

$api = [int](Get-Prop 'ro.build.version.sdk')
$abi = Get-Prop 'ro.product.cpu.abi'
$memory = "$(& $Adb -s $serial shell cat /proc/meminfo)" -replace '(?s).*?MemTotal:\s+(\d+).*', '$1'
Write-Host "Phone:   $(Get-Prop 'ro.product.manufacturer') $(Get-Prop 'ro.product.model')"
Write-Host "Android: $(Get-Prop 'ro.build.version.release') (API $api)"
Write-Host "Chip:    $(Get-Prop 'ro.soc.model'), $abi"
Write-Host "Memory:  $([math]::Round([double]$memory / 1000000, 1)) GB"
if ($api -lt 31) { throw 'Car Angels needs Android 12 or newer. Update the phone.' }
if ($abi -ne 'arm64-v8a') { throw 'Car Angels needs a 64-bit ARM phone.' }
Write-Host 'Ready. Run the app with: scripts\run.ps1 -Target Usb'
