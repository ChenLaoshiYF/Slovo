#!/bin/bash
# Read-only inventory by default. No signing assets should be checked into the repository.
set -euo pipefail
export LC_ALL=en_US.UTF-8
cd "$(dirname "$0")/.."
action="${1:---check}"
case "$action" in --check|--sign|--install) ;; *) echo "usage: $0 [--check|--sign|--install]" >&2;exit 64 ;; esac
if [[ "$(uname -s)" != Darwin ]]; then echo 'Requires a Mac with Xcode and the Apple development team selected.' >&2;exit 69;fi
command -v xcodebuild >/dev/null
command -v xcrun >/dev/null
command -v python3 >/dev/null
xcodebuild -version
xcrun --find devicectl >/dev/null
work="$(mktemp -d "${TMPDIR:-/tmp}/SlovoDevice.XXXXXXXX")"
trap 'rm -f "$work/destinations" "$work/device.log" "$work/profile.plist" "$work/devicectl.json" "$work/install.json" "$work/launch.json" "$work/signed.plist"; rmdir "$work" 2>/dev/null || true' EXIT
umask 077
# Only counts are printed. Avoid disclosing Apple IDs, signing identities or device names.
identities="$(security find-identity -v -p codesigning | awk '/"Apple Development:|"iPhone Developer:/{n++} END {print n+0}')"
echo "Valid development identities: $identities"
xcrun devicectl list devices --json-output "$work/devicectl.json" >"$work/device.log" 2>&1
python3 - "$work/devicectl.json" <<'PY'
import json,sys
rows=json.load(open(sys.argv[1]))["result"]["devices"]
phones=[d for d in rows if d.get("hardwareProperties",{}).get("deviceType") in ("iPhone","iPad") and d.get("hardwareProperties",{}).get("reality")!="virtual"]
print("iPhone/iPad records in CoreDevice (may be offline):",len(phones))
PY
if [[ "$action" == --check ]]; then exit 0; fi
if [[ "$identities" == 0 ]]; then echo "Missing Apple Development identity." >&2; exit 77; fi
: "${SLOVO_APPLE_TEAM:?Set your ten-character development team ID in the local environment}"
: "${SLOVO_IOS_UDID:?Select the connected device by its UDID in the local environment}"
if ! [[ "$SLOVO_APPLE_TEAM" =~ ^[A-Z0-9]{10}$ && "$SLOVO_IOS_UDID" =~ ^[A-Fa-f0-9-]{20,50}$ ]]; then echo "Check team and device format." >&2;exit 64;fi
proj=(-project Slovo.xcodeproj -scheme Slovo)
xcodebuild "${proj[@]}" -showdestinations >"$work/destinations" 2>&1
python3 - "$work/destinations" "$work/devicectl.json" <<'PY'
import json,os,sys,re
udid=os.environ["SLOVO_IOS_UDID"]
dest=open(sys.argv[1]).read().split("Ineligible destinations")[0]
if not any(re.search(r'\bplatform:\s*iOS\s*,',s) and re.search(r'\bid:\s*'+re.escape(udid)+r'\s*[,}]',s,re.I)for s in dest.splitlines()):
    sys.exit("Selected device is not an available iOS destination.")
hardware=[d.get("hardwareProperties",{}) for d in json.load(open(sys.argv[2]))["result"]["devices"]]
if not any(h.get("udid","").upper()==udid.upper() and h.get("deviceType") in ["iPhone","iPad"] and h.get("reality")!="virtual" for h in hardware):
    sys.exit("No paired physical device for this UDID.")
PY
destination="platform=iOS,id=$SLOVO_IOS_UDID"
out="${SLOVO_DEVICE_BUILD:-$HOME/Library/Developer/Xcode/DerivedData/SlovoOnDevice}"
mkdir -p "$out"
provision=()
if [[ "${SLOVO_ALLOW_PORTAL:-0}" == 1 ]];then provision=(-allowProvisioningUpdates);fi
# New device registration is intentionally not performed here.
if ! xcodebuild -quiet "${proj[@]}" -configuration Debug -destination "$destination" -derivedDataPath "$out" \
    "${provision[@]+"${provision[@]}"}" DEVELOPMENT_TEAM="$SLOVO_APPLE_TEAM" CODE_SIGN_STYLE=Automatic \
    CODE_SIGNING_ALLOWED=YES CODE_SIGNING_REQUIRED=YES build >"$out/device-build.log" 2>&1;then
  echo "Build failed. Inspect device-build.log locally. It may contain device identifiers." >&2
  exit 65
fi
app="$out/Build/Products/Debug-iphoneos/Slovo.app"
test -x "$app/Slovo"
codesign --verify --deep --strict "$app"
codesign -d --entitlements :- "$app" >"$work/signed.plist" 2>/dev/null
security cms -D -i "$app/embedded.mobileprovision" >"$work/profile.plist"
python3 - "$app/Info.plist" "$work/profile.plist" "$work/signed.plist" <<'PY'
import os,sys,plistlib,datetime,fnmatch
app,profile,entitlements=(plistlib.load(open(f,'rb'))for f in sys.argv[1:])
team=os.environ['SLOVO_APPLE_TEAM']
udid=os.environ['SLOVO_IOS_UDID'].lower()
bundle='studio.tingye.slovo'
if app['CFBundleIdentifier']!=bundle or 'iPhoneOS' not in app['CFBundleSupportedPlatforms']:sys.exit('Unexpected product or platform.')
if team not in profile.get('TeamIdentifier',[])or entitlements.get('com.apple.developer.team-identifier')!=team:sys.exit('Wrong team.')
if 'iOS' not in profile.get('Platform',[])or profile['ExpirationDate']<=datetime.datetime.now(datetime.timezone.utc).replace(tzinfo=None):sys.exit('Invalid provisioning profile.')
if udid not in [k.lower()for k in profile.get('ProvisionedDevices',[])]:sys.exit('Profile does not cover this device.')
identifier=entitlements.get('application-identifier','')
if not identifier.endswith('.'+bundle) or not fnmatch.fnmatchcase(identifier,profile['Entitlements']['application-identifier']):sys.exit('Wrong app identifier.')
print("Signed",bundle,app["CFBundleShortVersionString"],app["CFBundleVersion"])
PY
if [[ "$action" != --install ]]; then exit 0;fi
xcrun devicectl device install app --device "$SLOVO_IOS_UDID" "$app" --json-output "$work/install.json" >>"$work/device.log" 2>&1
xcrun devicectl device process launch --device "$SLOVO_IOS_UDID" studio.tingye.slovo --json-output "$work/launch.json" >>"$work/device.log" 2>&1
python3 - "$work/install.json" "$work/launch.json" <<'PY'
import json,sys
if any(json.load(open(f))["info"]["outcome"]!="success"for f in sys.argv[1:]):sys.exit("Install or launch not confirmed.")
print("Device installation and launch accepted. This is not a UI regression result.")
PY
