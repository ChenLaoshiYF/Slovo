param(
    [string]$Sdk = $env:ANDROID_HOME,
    [string]$Java = $env:JAVA_HOME,
    [string]$Keystore = "$PSScriptRoot/.local/watch-test.jks"
)
$ErrorActionPreference = "Stop"
if (-not $Sdk -or -not $Java) { throw "Supply -Sdk and -Java, or set ANDROID_HOME and JAVA_HOME." }
$tools = Join-Path $Sdk "build-tools/34.0.0"
$api = Join-Path $Sdk "platforms/android-26/android.jar"
$env:JAVA_HOME = $Java
$build = Join-Path $PSScriptRoot "build"
$classes = Join-Path $build "classes"
$package = Join-Path $build "Slovo-Watch.apk"
New-Item -ItemType Directory -Force -Path $classes, "$build/dex", "$PSScriptRoot/.local" | Out-Null
function Invoke-AndroidTool ($Program, [string[]]$Options) {
    & $Program @Options
    if ($LASTEXITCODE -ne 0) { throw "Build failed at $Program" }
}
$source = Get-ChildItem "$PSScriptRoot/src/*.java" | Select-Object -ExpandProperty FullName
Invoke-AndroidTool "$Java/bin/javac.exe" (@("--release", "8", "-encoding", "UTF-8", "-classpath", $api, "-d", $classes) + $source)
Compress-Archive -Path "$classes/*" -DestinationPath "$build/watch.zip" -Force
Invoke-AndroidTool "$tools/d8.bat" @("--release", "--min-api", "26", "--lib", $api, "--output", "$build/dex", "$build/watch.zip")
Invoke-AndroidTool "$tools/aapt.exe" @("package", "-f", "-M", "$PSScriptRoot/AndroidManifest.xml", "-I", $api, "-S", "$PSScriptRoot/res", "-A", "$PSScriptRoot/assets", "-F", "$build/unsigned.apk", "$build/dex")
Invoke-AndroidTool "$tools/zipalign.exe" @("-f", "4", "$build/unsigned.apk", "$build/aligned.apk")
if (-not (Test-Path -LiteralPath $Keystore)) {
    if (-not $Keystore.EndsWith("/.local/watch-test.jks")) { throw "Keystore not found." }
    Invoke-AndroidTool "$Java/bin/keytool.exe" @("-genkeypair", "-storetype", "JKS", "-keystore", $Keystore, "-alias", "watch-test", "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650", "-dname", "CN=Slovo Watch Test", "-storepass", "android", "-keypass", "android")
}
$signingOptions = @("sign", "--ks", $Keystore)
if ($Keystore.EndsWith("/.local/watch-test.jks")) { $signingOptions += @("--ks-pass", "pass:android") }
Invoke-AndroidTool "$tools/apksigner.bat" ($signingOptions + @("--out", $package, "$build/aligned.apk"))
Invoke-AndroidTool "$tools/apksigner.bat" @("verify", "--verbose", $package)
Get-Item $package | Select-Object FullName, Length

