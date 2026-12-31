# Validates a local package without sending credentials or identifiers off this computer.
# Installation requires an explicit target AND -Install. Existing user data is kept.
[CmdletBinding()]
param(
    [string] $Hap,
    [string] $Hdc = 'hdc',
    [string] $SignTool,
    [string] $Device,
    [string] $Report,
    [switch] $Build,
    [switch] $Install,
    [string] $Hvigor = 'hvigorw'
)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$project=Get-Content -LiteralPath (Join-Path $root 'AppScope/app.json5') -Raw -Encoding UTF8 | ConvertFrom-Json
$bundle=$project.app.bundleName
if ($bundle -ne 'studio.tingye.reader') {throw 'Unexpected bundle ID'}
$check=[ordered]@{
    bundle=$bundle
    expectedVersion=$project.app.versionName
    checkedUTC=[DateTime]::UtcNow.ToString('o')
    deviceCount=0
    stage='preflight'
    installed=$false
    launched=$false
}
function Invoke-SlovoHdc {
    param([string[]] $Parameters)
    $lines=& $Hdc @Parameters 2>&1
    if($LASTEXITCODE -ne 0){throw 'HDC command failed. Check the local device connection.'}
    return (($lines -join [Environment]::NewLine).Trim())
}
function Invoke-SlovoTarget {
    param([string[]] $Parameters)
    return Invoke-SlovoHdc (@('-t',$Device)+$Parameters)
}
function Test-SlovoPackageSignature {
    param([string[]] $Parameters)
    $lines=& java -jar $SignTool @Parameters 2>&1
    if ($LASTEXITCODE -ne 0 -or ($lines -join ' ') -notmatch '(verify-app|verify-profile) success') {
        throw 'HAP or signed profile did not pass the local SDK verifier.'
    }
}
$temp=Join-Path ([IO.Path]::GetTempPath()) ('slovo-hap-'+[guid]::NewGuid().ToString('N'))
try {
    $cmd=Get-Command $Hdc -CommandType Application -ErrorAction SilentlyContinue
    if($cmd){
        $Hdc=$cmd.Source
        if(!$SignTool){$SignTool=Join-Path (Split-Path $Hdc -Parent) 'lib/hap-sign-tool.jar'}
        $targets=@((Invoke-SlovoHdc @('list','targets')) -split '\r?\n' | ForEach-Object { $_.Trim() } |
            Where-Object { $_ -and $_ -ne '[Empty]' -and $_ -notmatch '^[\[\*]' })
        $check.deviceCount=$targets.Count
    }
    if($Build){
        if($Hap){throw 'Specify either -Build or -Hap.'}
        $profileText=Get-Content -LiteralPath (Join-Path $root 'build-profile.json5') -Encoding UTF8 -Raw
        if($profileText -notmatch 'signingConfigs' -or $profileText -notmatch 'signingConfig["'']?\s*:'){
            throw 'No local commercial HarmonyOS signing configuration is selected. Configure the team in DevEco Studio.'
        }
        $check.stage='build'
        $start=[datetime]::UtcNow.AddSeconds(-2)
        Push-Location -LiteralPath $root
        try{
            & $Hvigor --mode module -p module=entry@default -p product=default -p buildMode=debug assembleHap --no-daemon | Out-Null
            if($LASTEXITCODE -ne 0){throw 'DevEco build failed.'}
        }finally{Pop-Location}
        $results=@(Get-ChildItem -LiteralPath (Join-Path $root 'entry/build') -Recurse -File -Filter '*-signed.hap' |
            Where-Object {$_.LastWriteTimeUtc -ge $start})
        if($results.Count -ne 1){throw 'Expected exactly one newly signed HAP.'}
        $Hap=$results[0].FullName
    }
    if(!$Hap){
        if($Install){throw 'Select -Hap or -Build before installing.'}
        $check.stage='no-package'
    }else{
        $check.stage='verify-package'
        if(!$SignTool -or !(Test-Path -LiteralPath $SignTool -PathType Leaf)){throw 'The installed HarmonyOS SDK hap-sign-tool.jar is required.'}
        $Hap=(Resolve-Path -LiteralPath $Hap).Path
        $check.sha256=(Get-FileHash -LiteralPath $Hap -Algorithm SHA256).Hash.ToLowerInvariant()
        New-Item -Path $temp -ItemType Directory -ErrorAction Stop | Out-Null
        $cert=Join-Path $temp 'chain.cer'
        $signed=Join-Path $temp 'signed.p7b'
        $result=Join-Path $temp 'verified.json'
        Test-SlovoPackageSignature @('verify-app','-inFile',$Hap,'-outCertChain',$cert,'-outProfile',$signed)
        Test-SlovoPackageSignature @('verify-profile','-inFile',$signed,'-outFile',$result)
        $content=Get-Content -LiteralPath $result -Raw -Encoding UTF8|ConvertFrom-Json
        if($content.verifiedPassed -ne $true){throw 'Profile rejected by the SDK.'}
        $check.signatureVerified=$true
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        $zip=[IO.Compression.ZipFile]::OpenRead($Hap)
        try{
            $reader=[IO.StreamReader]::new($zip.GetEntry('module.json').Open())
            try{$metadata=$reader.ReadToEnd()|ConvertFrom-Json}finally{$reader.Dispose()}
        }finally{$zip.Dispose()}
        $app=$metadata.app
        $check.sdk=$app.compileSdkType
        $check.profileType=$content.content.type
        if($app.bundleName -ne $bundle -or $app.versionCode -ne $project.app.versionCode -or $app.versionName -ne $project.app.versionName -or $metadata.module.name -ne 'entry'){
            throw 'HAP bundle, entry or version does not match this checkout.'
        }
        if($app.compileSdkType -ne 'HarmonyOS'){
            $check.stage='non-commercial-sdk'
            if($Install){throw 'OpenHarmony test package. Never install on a commercial device.'}
        }else{
            if($content.content.'bundle-info'.'bundle-name' -ne $bundle){throw 'The profile does not match the bundle.'}
            $now=[DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
            if($content.content.validity.'not-before' -gt $now -or $content.content.validity.'not-after' -le $now){throw 'Inactive profile.'}
            $check.stage='verified-without-install'
            if($Install){
                if(!$cmd -or !$Device -or $Device -notmatch '^[A-Za-z0-9._:-]{3,96}$' -or $targets -cnotcontains $Device){throw 'Select an explicit, connected HDC target.'}
                if($content.content.type -ne 'debug'){throw 'This development smoke test accepts debug profiles only.'}
                $check.stage='target-check'
                $model=Invoke-SlovoTarget @('shell','param','get','const.product.model')
                $cpu=Invoke-SlovoTarget @('shell','param','get','const.product.cpu.abilist')
                $system=Invoke-SlovoTarget @('shell','param','get','const.product.software.version')
                if(!$model -or $model -match 'emulator|qemu|virtual|simulator|sdk_|generic' -or $cpu -notmatch 'arm64' -or $system -notmatch 'HarmonyOS'){
                    throw 'Could not establish a physical ARM64 HarmonyOS target.'
                }
                $check.stage='install'
                if((Get-FileHash -LiteralPath $Hap -Algorithm SHA256).Hash.ToLowerInvariant() -ne $check.sha256){throw 'Package changed after verification.'}
                $installation=Invoke-SlovoTarget @('install','-r',$Hap)
                if($installation -notmatch 'install.*success'){throw 'Installation was declined. No uninstall or data reset was attempted.'}
                $check.installed=$true
                $check.stage='launch'
                $startApp=Invoke-SlovoTarget @('shell','aa','start','-a','EntryAbility','-b',$bundle)
                if($startApp -notmatch 'success'){throw 'EntryAbility launch failed.'}
                Start-Sleep -Seconds 4
                $procList=Invoke-SlovoTarget @('shell','pidof',$bundle)
                if($procList -notmatch '^\d+'){throw 'No live process after launch.'}
                $check.launched=$true
                $check.stage='device-started'
            }
        }
    }
}finally{
    # Exact temporary filenames only. No package, key store, or project settings are modified.
    foreach($file in @('verified.json','signed.p7b','chain.cer')){
        $local=Join-Path $temp $file
        if(Test-Path -LiteralPath $local){Remove-Item -LiteralPath $local -Force}
    }
    if(Test-Path -LiteralPath $temp){[IO.Directory]::Delete($temp,$false)}
    $json=$check|ConvertTo-Json
    if($Report){$json|Set-Content -LiteralPath $Report -Encoding UTF8}
    Write-Output $json
}
