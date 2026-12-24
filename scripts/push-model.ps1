# Copies a .litertlm model straight into the debug app on the emulator.
# Example: scripts\push-model.ps1 D:\models\Qwen3-0.6B.litertlm
param([Parameter(Mandatory)][string]$Model)
. "$PSScriptRoot\env.ps1"
$file = Get-Item $Model
if ($file.Name -notmatch '^[\w.-]+\.litertlm$') { throw 'Expected a .litertlm file whose name has no spaces.' }
$serial = Get-S25Serial
if (-not $serial) { throw 'The Galaxy S25 emulator is not running.' }

$staged = "/data/local/tmp/$($file.Name)"
& $Adb -s $serial push $file.FullName $staged
if ($LASTEXITCODE -ne 0) { throw 'The model could not be copied to the emulator.' }
& $Adb -s $serial shell "run-as $AppId sh -c 'mkdir -p files/models && cp $staged files/models/'"
$copied = $LASTEXITCODE
& $Adb -s $serial shell rm $staged
if ($copied -ne 0) { throw 'The model could not be copied into the app. Install the app first.' }
Write-Host "$($file.Name) is ready. Open AI engine in the app to load it."
