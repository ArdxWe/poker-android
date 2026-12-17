$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath $PSScriptRoot
try {
    if (Test-Path -LiteralPath '.tools/java/bin/java.exe') {
        $env:JAVA_HOME = (Resolve-Path '.tools/java').Path
    }
    if (Test-Path -LiteralPath '.tools/sdk/platforms/android-35/android.jar') {
        $env:ANDROID_HOME = (Resolve-Path '.tools/sdk').Path
    }
    & .\gradlew.bat testDebugUnitTest assembleDebug
    if ($LASTEXITCODE -ne 0) { throw "Android build failed: $LASTEXITCODE" }
} finally {
    Pop-Location
}
