# Creates the Galaxy_S25 virtual phone. Safe to run again: an existing one is left alone.
. "$PSScriptRoot\env.ps1"

$avdHome = "$env:USERPROFILE\.android\avd"
$avd = "$avdHome\$AvdName.avd"
if (Test-Path "$avdHome\$AvdName.ini") { Write-Host "$AvdName already exists."; return }

$image = 'system-images\android-36\google_apis_playstore\x86_64'
if (-not (Test-Path "$Sdk\$image\system.img")) {
    throw 'Install "Google Play Intel x86_64 Atom System Image" for API 36 in Android Studio > SDK Manager.'
}

# Real S25: 6.2 inch 1080x2340 screen, 8 cores, 12 GB of memory.
# The virtual phone gets 6 cores and 8 GB so that a 32 GB computer keeps enough for Gradle and the IDE.
New-Item -ItemType Directory -Force $avd | Out-Null
@"
avd.ini.encoding=UTF-8
path=$avd
path.rel=avd\$AvdName.avd
target=android-36
"@ | Set-Content "$avdHome\$AvdName.ini" -Encoding ascii
@"
avd.ini.encoding=UTF-8
AvdId=$AvdName
avd.ini.displayname=Galaxy S25
abi.type=x86_64
hw.cpu.arch=x86_64
hw.cpu.ncore=6
hw.ramSize=8192
vm.heapSize=512
hw.lcd.width=1080
hw.lcd.height=2340
hw.lcd.density=480
hw.gpu.enabled=yes
hw.gpu.mode=host
hw.keyboard=yes
hw.mainKeys=no
hw.camera.back=virtualscene
hw.camera.front=emulated
hw.accelerometer=yes
hw.gyroscope=yes
hw.battery=yes
hw.gps=yes
disk.dataPartition.size=32G
image.sysdir.1=$image\
tag.id=google_apis_playstore
PlayStore.enabled=true
fastboot.forceColdBoot=no
showDeviceFrame=no
skin.name=1080x2340
skin.path=1080x2340
"@ | Set-Content "$avd\config.ini" -Encoding ascii
Write-Host "$AvdName created."
