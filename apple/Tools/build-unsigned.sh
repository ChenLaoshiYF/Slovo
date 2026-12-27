#!/bin/bash
set -euo pipefail
export LC_ALL=en_US.UTF-8
cd apple
dist="$GITHUB_WORKSPACE/dist"
mkdir -p "$dist"
xcodebuild -version | tee "$dist/toolchain.log"
app="$RUNNER_TEMP/DerivedData/Build/Products/Release-iphonesimulator/Slovo.app"
task="${1:-all}"
export NSUnbufferedIO=YES
project=(-project Slovo.xcodeproj -scheme Slovo -configuration Release -derivedDataPath "$RUNNER_TEMP/DerivedData" CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= COMPILER_INDEX_STORE_ENABLE=NO)
if [[ "$task" = device || "$task" = all ]]; then
xcodebuild -quiet "${project[@]}" -destination 'generic/platform=iOS'  build 2>&1 | tee "$dist/iphoneos.log"
product="$RUNNER_TEMP/DerivedData/Build/Products/Release-iphoneos/Slovo.app"
test -x "$product/Slovo"
version=$(/usr/libexec/PlistBuddy -c 'Print :CFBundleShortVersionString' "$product/Info.plist")
test "$version" = '0.15.2'
test "$(/usr/libexec/PlistBuddy -c 'Print :CFBundleVersion' "$product/Info.plist")" = 31
lipo -archs "$product/Slovo" | tee "$dist/device-arch.txt"
mkdir -p "$RUNNER_TEMP/ipa/Payload"
ditto "$product" "$RUNNER_TEMP/ipa/Payload/Slovo.app"
(cd "$RUNNER_TEMP/ipa" && /usr/bin/zip -q -r "$dist/Slovo-0.15.2-unsigned.ipa" Payload)
unzip -tq "$dist/Slovo-0.15.2-unsigned.ipa"
fi
if [[ "$task" = simulator || "$task" = all ]]; then
xcodebuild -quiet "${project[@]}" -destination 'generic/platform=iOS Simulator'  build 2>&1 | tee "$dist/iphonesimulator.log"
app="$RUNNER_TEMP/DerivedData/Build/Products/Release-iphonesimulator/Slovo.app"
test -x "$app/Slovo"
lipo -archs "$app/Slovo" | tee "$dist/simulator-arch.txt"
/usr/bin/codesign --force --sign - --timestamp=none "$app"
ditto -c -k --keepParent "$app" "$dist/Slovo-0.15.2-simulator.zip"
fi
if [[ "$task" = device || "$task" = simulator ]]; then exit 0; fi
xcrun simctl list runtimes | tee -a "$dist/toolchain.log"
xcrun simctl list devices -j available > "$RUNNER_TEMP/devices.json"
for kind in iPhone iPad; do
  if [[ "$task" != all && "$task" != "$kind" ]]; then continue; fi
  device=$(python3 - "$RUNNER_TEMP/devices.json" "$kind" <<'PY'
import json,sys
systems=json.load(open(sys.argv[1]))['devices']
for key in sorted(systems,key=lambda key: ("iOS-18-" in key,key),reverse=True):
 if 'SimRuntime.iOS-' not in key: continue
 for d in systems[key]:
  if d['name'].startswith(sys.argv[2]) and d.get("isAvailable",True):
   print(d['udid']);exit(0)
raise SystemExit('Missing '+sys.argv[2])
PY
  )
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

