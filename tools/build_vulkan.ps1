# Host prerequisites: Windows, CMake, Ninja, x86_64 MinGW GCC and Android NDK r27c.
# Dependencies are supplied by the caller. No network access, global PATH or SDK edits.
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$SourceRoot,
    [string]$Ndk="$env:LOCALAPPDATA/Android/Sdk/ndk/android-ndk-r27c",
    [ValidateSet("arm64-v8a","x86_64")][string[]]$Abis=@("arm64-v8a","x86_64"),
    [ValidateRange(1,16)][int]$Jobs=4
)
$ErrorActionPreference="Stop"
function Get-BuildPath([string]$Item) { (Resolve-Path -LiteralPath $Item).Path.Replace('\','/') }
$deps=Get-BuildPath $SourceRoot
$ndk=Get-BuildPath $Ndk
$main=Get-BuildPath "$PSScriptRoot/../app/src/main"
$compiler=Get-BuildPath (Get-Command gcc.exe -CommandType Application|Select-Object -First 1).Source
$cxx=Get-BuildPath (Get-Command g++.exe -CommandType Application|Select-Object -First 1).Source
$tools="$ndk/toolchains/llvm/prebuilt/windows-x86_64"
$triples=@{"arm64-v8a"="aarch64";"x86_64"="x86_64"}
$llama=Get-BuildPath "$deps/llama.cpp-b7371"
$headers=Get-BuildPath "$deps/Vulkan-Headers-1.3.296/include"
$glsl=Get-BuildPath "$ndk/shader-tools/windows-x86_64/glslc.exe"
$hostFile="$deps/slovo-shaders-host.cmake"
$settings=@("set(CMAKE_C_COMPILER ""$compiler"")","set(CMAKE_CXX_COMPILER ""$cxx"")",'set(CMAKE_EXE_LINKER_FLAGS "-static -static-libgcc -static-libstdc++")')
[IO.File]::WriteAllLines($hostFile,[string[]]$settings,[Text.UTF8Encoding]::new($false))
foreach($abi in $Abis){
    $build="$deps/slovo-build-$abi"
    $triple=$triples[$abi]
    $flags=@("-DCMAKE_TOOLCHAIN_FILE=$ndk/build/cmake/android.toolchain.cmake","-DCMAKE_BUILD_TYPE=Release",
        "-DANDROID_ABI=$abi","-DANDROID_PLATFORM=android-26","-DANDROID_STL=c++_static","-DSLOVO_VULKAN=ON",
        "-DLLAMA_SOURCE=$llama","-DVulkan_INCLUDE_DIR=$headers",
        "-DVulkan_LIBRARY=$tools/sysroot/usr/lib/$triple-linux-android/29/libvulkan.so",
        "-DVulkan_GLSLC_EXECUTABLE=$glsl","-DGGML_VULKAN_SHADERS_GEN_TOOLCHAIN=$hostFile",
        "-DCMAKE_POLICY_VERSION_MINIMUM=3.5")
    & cmake -G Ninja -S "$main/cpp" -B $build @flags
    if($LASTEXITCODE -ne 0){throw "CMake configuration failed for $abi"}
    & cmake --build $build --target slovo_vulkan -j $Jobs
    if($LASTEXITCODE -ne 0){throw "Vulkan build failed for $abi"}
    $dest="$main/jniLibs/$abi"
    [void](New-Item -ItemType Directory -Path $dest -Force)
    $so="$build/libslovo_vulkan.so"
    & "$tools/bin/llvm-strip.exe" --strip-unneeded $so -o "$dest/libslovo_vulkan.so"
    if($LASTEXITCODE -ne 0){throw "strip failed for $abi"}
    Get-FileHash "$dest/libslovo_vulkan.so" -Algorithm SHA256
}
