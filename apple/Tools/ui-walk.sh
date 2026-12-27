#!/bin/bash
set -euo pipefail
export LC_ALL=en_US.UTF-8 NSUnbufferedIO=YES
mkdir -p evidence
xcodebuild -version
plutil -lint apple/Slovo.xcodeproj/project.pbxproj
export SLOVO_DEVICE_KIND="${SLOVO_DEVICE_KIND:-iPad}"
device=$(xcrun simctl list devices available -j | python3 -c '
import json,sys,os
pool=json.load(sys.stdin)["devices"]
candidates=[(120*("iOS-18-5" in r)+60*("iOS-18-" in r)+30*("11-inch" in d["name"])+10*("M4" in d["name"])+30*(d["name"]=="iPhone 16"),d["udid"]) for r,ds in pool.items() if "SimRuntime.iOS" in r for d in ds if d["name"].startswith(os.environ["SLOVO_DEVICE_KIND"])]
print(max(candidates)[1])')
echo "$device"
xcrun simctl boot "$device" || true
trap 'xcrun simctl shutdown "$device" >/dev/null 2>&1 || true' EXIT
args=(-project apple/Slovo.xcodeproj -scheme Slovo -destination "platform=iOS Simulator,id=$device" -configuration Release -derivedDataPath "$RUNNER_TEMP/UITestBuild" -parallel-testing-enabled NO -disable-concurrent-testing -destination-timeout 160 COMPILER_INDEX_STORE_ENABLE=NO)
xcodebuild -quiet build-for-testing "${args[@]}" 2>&1 | tee evidence/build.log
xcrun simctl bootstatus "$device" -b
xcrun simctl list devices booted | tee evidence/device.txt
set +e
xcodebuild test-without-building "${args[@]}" -resultBundlePath "$RUNNER_TEMP/walk.xcresult" -test-timeouts-enabled YES -default-test-execution-time-allowance 2700 -maximum-test-execution-time-allowance 2800 2>&1 | tee evidence/trace.log
rc=${PIPESTATUS[0]}
xcrun simctl io "$device" screenshot evidence/end.png
folder=$(xcrun simctl get_app_container "$device" studio.tingye.slovo.uitests.xctrunner data)
if [[ -n "$folder" && -d "$folder/Documents" ]]; then cp "$folder"/Documents/*.png evidence/; fi
if [[ ! -s evidence/37-complete.png ]]; then
  xcrun xcresulttool export attachments --path "$RUNNER_TEMP/walk.xcresult" --output-path "$RUNNER_TEMP/attachments"
  python3 - <<'PY'
import pathlib,os,shutil,json
d=pathlib.Path(os.environ["RUNNER_TEMP"])/'attachments'
for test in json.load(open(d/'manifest.json')):
 for f in test['attachments']:
  name=f.get('suggestedHumanReadableName','')
  if name and name.endswith('.png'):
   shutil.copy2(d/f['exportedFileName'],pathlib.Path('evidence')/pathlib.Path(name).name)
PY
fi
exit "$rc"
