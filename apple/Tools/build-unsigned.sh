#!/bin/bash
set -euo pipefail
export LC_ALL=en_US.UTF-8
cd "$(dirname "$0")/.."
: "${RUNNER_TEMP:=$(mktemp -d)}"
export RUNNER_TEMP
dist="${GITHUB_WORKSPACE:-$(cd .. && pwd)}/dist"
project_setting() {
  local values
  values=$(awk -v key="$1" '$1 == key { gsub(/;/, "", $3); print $3 }' Slovo.xcodeproj/project.pbxproj | sort -u)
  [[ "$values" =~ ^[0-9]+([.][0-9]+)*$ ]] || { echo "Missing or conflicting $1" >&2; return 1; }
  printf '%s\n' "$values"
}
release=$(project_setting MARKETING_VERSION)
build=$(project_setting CURRENT_PROJECT_VERSION)
verify_bundle() {
  test "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "$1/Info.plist")" = "$release"
  test "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleVersion' "$1/Info.plist")" = "$build"
}
echo "Slovo $release ($build)"
mkdir -p "$dist"
xcodebuild -version | tee "$dist/toolchain.log"
app="$RUNNER_TEMP/DerivedData/Build/Products/Release-iphonesimulator/Slovo.app"
task="${1:-all}"
export NSUnbufferedIO=YES
project=(-project Slovo.xcodeproj -scheme Slovo -configuration Release -derivedDataPath "$RUNNER_TEMP/DerivedData" CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= COMPILER_INDEX_STORE_ENABLE=NO)
case "$task" in all|iPhone|iPad|simulator|device) ;; *) echo "Unknown build target" >&2; exit 64 ;; esac
if [[ "$task" = device || "$task" = all ]]; then
xcodebuild -quiet "${project[@]}" -destination 'generic/platform=iOS'  build 2>&1 | tee "$dist/iphoneos.log"
product="$RUNNER_TEMP/DerivedData/Build/Products/Release-iphoneos/Slovo.app"
test -x "$product/Slovo"
verify_bundle "$product"
lipo -archs "$product/Slovo" | tee "$dist/device-arch.txt"
mkdir -p "$RUNNER_TEMP/ipa/Payload"
ditto "$product" "$RUNNER_TEMP/ipa/Payload/Slovo.app"
(cd "$RUNNER_TEMP/ipa" && /usr/bin/zip -q -r "$dist/Slovo-${release}-unsigned.ipa" Payload)
unzip -tq "$dist/Slovo-${release}-unsigned.ipa"
fi
if [[ "$task" != device ]]; then
xcodebuild -quiet "${project[@]}" -destination 'generic/platform=iOS Simulator'  build 2>&1 | tee "$dist/iphonesimulator.log"
app="$RUNNER_TEMP/DerivedData/Build/Products/Release-iphonesimulator/Slovo.app"
test -x "$app/Slovo"
verify_bundle "$app"
lipo -archs "$app/Slovo" | tee "$dist/simulator-arch.txt"
/usr/bin/codesign --force --sign - --timestamp=none "$app"
ditto -c -k --keepParent "$app" "$dist/Slovo-${release}-simulator.zip"
fi
if [[ "$task" = device || "$task" = simulator ]]; then exit 0; fi
xcrun simctl list runtimes | tee -a "$dist/toolchain.log"
xcrun simctl list devices -j available > "$RUNNER_TEMP/devices.json"
for kind in iPhone iPad; do
  if [[ "$task" != all && "$task" != "$kind" ]]; then continue; fi
  device=$(python3 Tools/choose-simulator.py "$kind" < "$RUNNER_TEMP/devices.json")
  echo "Preparing $kind with $device"
  trap 'xcrun simctl shutdown "$device" >/dev/null 2>&1 || true' EXIT
  xcrun simctl boot "$device" || true
  xcrun simctl bootstatus "$device" -b
  xcrun simctl install "$device" "$app"
  log="$dist/$kind.log"
  xcrun simctl launch --terminate-running-process "$device" studio.tingye.slovo -AppleLanguages '(zh-Hans)' -AppleLocale zh_CN | tee "$log"
  sleep 14
  xcrun simctl io "$device" screenshot "$dist/$kind.png"
  pid=$(awk '/studio\.tingye\.slovo: /{print $NF}' "$log")
  proc=$(ps -p "$pid" -o comm=)
  [[ "$proc" = */Slovo.app/Slovo || "$proc" = Slovo ]]
  printf '%s running %s %s\n' "$pid" 'studio.tingye.slovo' "$proc" | tee -a "$log"
  grep -Eq '^[[:space:]]*[0-9]+[[:space:]]' "$log"
  xcrun simctl shutdown "$device"
  trap - EXIT
done

