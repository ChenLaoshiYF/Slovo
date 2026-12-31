# Build Slovo's retrieval kernels using Android NDK r27c. No external weights.
[CmdletBinding()]
param(
  [string]$Ndk="$env:LOCALAPPDATA/Android/Sdk/ndk/android-ndk-r27c",
  [string]$App="$PSScriptRoot/../app/src/main"
)
$ErrorActionPreference='Stop'
$bin=Join-Path $Ndk 'toolchains/llvm/prebuilt/windows-x86_64/bin'
$compiler=Join-Path $bin 'clang++.exe'
$targets=[ordered]@{'arm64-v8a'='aarch64-linux-android'; 'x86_64'='x86_64-linux-android';'armeabi-v7a'='armv7a-linux-androideabi'}
foreach($abi in $targets.Keys){
  $target=$targets[$abi]
  $dest=Join-Path $App "jniLibs/$abi"
  [void](New-Item -ItemType Directory -Force -Path $dest)
  $flags=@('-O3','-std=c++17','-Wall','-Wextra','-Wno-deprecated-declarations','-fPIC','-fvisibility=hidden','-fno-exceptions','-ffunction-sections','-fdata-sections','-Wl,--gc-sections','-Wl,-s','-Wl,-z,max-page-size=16384','-Wl,-z,relro,-z,now','-Wl,--no-undefined','-shared','-static-libstdc++')
  & $compiler @flags "--target=$($target)26" "$App/cpp/vector_cpu.cpp" '-Wl,-soname,libslovo_vector.so' -o "$dest/libslovo_vector.so"
  if($LASTEXITCODE -ne 0){throw "Vector CPU compile failed $abi"}
  if($abi -ne 'armeabi-v7a'){
    & $compiler @flags "--target=$($target)29" "$App/cpp/example_accelerator.cpp" -lneuralnetworks '-Wl,-soname,libslovo_accelerator.so' -o "$dest/libslovo_accelerator.so"
    if($LASTEXITCODE -ne 0){throw "Accelerator compile failed $abi"}
  }
  Write-Output "Built $abi"
}
