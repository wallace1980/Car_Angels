# Builds the signed files for Google Play and for direct installation, checks their signature and copies them to deliverables\.
# Needs the upload key, see docs\GOOGLE_PLAY.md.
. "$PSScriptRoot\env.ps1"
if (-not (Test-Path "$env:USERPROFILE\.carangels\signing.properties")) { throw 'No upload key found. See docs\GOOGLE_PLAY.md.' }

# Two runs, because an app bundle cannot be built together with one APK per processor type.
# The Kotlin code is always compiled from scratch: after a partial compile, a release once crashed in the store because
# one class lacked a field that another one used.
Invoke-Gradle :app:testDebugUnitTest :app:compileReleaseKotlin --rerun :app:assembleRelease '-Pkotlin.incremental=false'
Invoke-Gradle :app:bundleRelease '-Pkotlin.incremental=false'

$out = "$Root\app\build\outputs"
$info = Get-Content "$out\apk\release\output-metadata.json" -Raw | ConvertFrom-Json
$version = $info.elements[0].versionName
$target = "$Root\deliverables"
New-Item -ItemType Directory -Force $target | Out-Null
Get-ChildItem $target -File | Where-Object Extension -in '.apk', '.aab' | Remove-Item

$apk = "$target\CarAngels-$version-arm64.apk"
$aab = "$target\CarAngels-$version.aab"
Copy-Item "$out\apk\release\app-arm64-v8a-release.apk" $apk
Copy-Item "$out\bundle\release\app-release.aab" $aab

$tools = Get-ChildItem "$Sdk\build-tools" -Directory | Sort-Object { [version]($_.Name -replace '-.*') } | Select-Object -Last 1
& "$($tools.FullName)\apksigner.bat" verify $apk
if ($LASTEXITCODE -ne 0) { throw 'The APK is not signed correctly.' }
# Its answer is translated, so only the exit code counts. An unsigned file has no signature block in META-INF.
& "$env:JAVA_HOME\bin\jarsigner.exe" -verify $aab | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'The app bundle is not signed correctly.' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead($aab)
try { if (-not ($zip.Entries | Where-Object FullName -like 'META-INF/*.RSA')) { throw 'The app bundle is not signed.' } } finally { $zip.Dispose() }

$lines = Get-ChildItem $target -File | Where-Object Extension -in '.apk', '.aab' | ForEach-Object {
    "$((Get-FileHash $_.FullName -Algorithm SHA256).Hash.ToLower())  $($_.Name)"
}
[IO.File]::WriteAllText("$target\SHA256SUMS.txt", ($lines -join "`n") + "`n")
Get-ChildItem $target | Select-Object Name, @{ n = 'MB'; e = { [math]::Round($_.Length / 1MB, 1) } }
