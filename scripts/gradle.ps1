# Runs Gradle with the right JDK. Example: scripts\gradle.ps1 :app:testDebugUnitTest
. "$PSScriptRoot\env.ps1"
Invoke-Gradle @args
