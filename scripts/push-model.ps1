# Copies a .litertlm model from this computer into the app, instead of downloading it on the phone.
# Example: scripts\push-model.ps1 D:\models\gemma-4-E2B-it.litertlm -Target Usb
param(
    [Parameter(Mandatory)][string]$Model,
    [ValidateSet('Virtual', 'Usb')][string]$Target = 'Virtual'
)
. "$PSScriptRoot\env.ps1"
$file = Get-Item $Model
if ($file.Name -notmatch '^[\w.-]+\.litertlm$') { throw 'Expected a .litertlm file whose name has no spaces.' }
$serial = Get-TargetSerial $Target
$folder = "/sdcard/Android/data/$AppId/files/models"
& $Adb -s $serial shell "ls -d $folder" | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Install and open the app once first.' }
& $Adb -s $serial push $file.FullName "$folder/$($file.Name)"
if ($LASTEXITCODE -ne 0) { throw 'The model could not be copied.' }
Write-Host "$($file.Name) is ready. Open Settings > Models in the app to load it."
