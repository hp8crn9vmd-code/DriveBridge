#!/usr/bin/env bash
# Compile the unified DriveBridge debug APK for an ARM64 Android host.
# CI-only, evidence-only. No deployment or phone execution is authorized here.
set -euo pipefail
umask 077
root="$(git rev-parse --show-toplevel)"
cd "$root"
work="$(mktemp -d "${RUNNER_TEMP:-/tmp}/db-phone-build.XXXXXXXX")"
trap 'rm -rf -- "$work"' EXIT
evidence="$root/guest-arm64-host-build-evidence"
mkdir -p "$evidence"
git rev-parse HEAD > "$evidence/drivebridge-commit.txt"
git init "$work/qube-source"
git -C "$work/qube-source" remote add origin https://github.com/rhn-1k/QubeVM.git
git -C "$work/qube-source" fetch --depth=1 origin 7723b0feaab3b24a62b0c2da6959ce02adbd8f86
git -C "$work/qube-source" checkout --detach FETCH_HEAD
curl --fail --location --retry 3 --connect-timeout 30 --max-time 600 \
    --proto '=https' --proto-redir '=https' -o "$work/qube.apk" \
    https://github.com/rhn-1k/QubeVM/releases/download/7.1.6/qube-q11.1.3-android-arm64-v8a-release.apk
echo "37c633b161182e7c600f8401f74429ef6914abb6bef293ab67fb9d72916cb727  $work/qube.apk" | sha256sum -c -
python3 tools/qube-lab/stage-native-load-lab.py "$work/qube.apk" "$work/qube-source" android/app "$evidence" arm64-v8a
# Explicit opt-in is compiled only into this manual, disposable phone LAB build.
printf 'foreground-only ARM64 debug LAB\n' > android/app/src/debug/assets/allow-phone-arm64-lab
cd android
for attempt in 1 2 3; do
    log="$evidence/gradle-attempt-$attempt.log"
    if ./gradlew --no-daemon -Pdrivebridge.phoneVmLab=true :app:assembleDebug :app:assembleDebugAndroidTest 2>&1 | tee "$log"; then
        break
    fi
    if ! grep -Fq 'Received status code 429 from server: Too Many Requests' "$log" ||
       ! grep -Fq 'https://repo.maven.apache.org/maven2/' "$log" ||
       grep -Eq 'Compilation error|Dependency verification failed|^e: |error: ' "$log" ||
       test "$attempt" = 3; then
        exit 1
    fi
    sleep "$((60 * attempt))"
done
cd "$root"
apk="android/app/build/outputs/apk/debug/app-debug.apk"
python3 tools/qube-lab/verify-unified-native-apk.py "$apk" "$evidence/inventory.json" "$evidence/unified-apk-native-inventory.json"
python3 - "$apk" "$evidence" <<'PY'
import hashlib,json,pathlib,sys,zipfile
apk,out=map(pathlib.Path,sys.argv[1:])
roms=json.loads((out/"rom-inventory.json").read_text())["roms"]
with zipfile.ZipFile(apk) as z:
    members=z.namelist()
    if members.count("assets/allow-phone-arm64-lab")!=1:
        raise RuntimeError("Missing explicit phone LAB opt-in asset")
    actual={n.split("/")[1] for n in members if n.startswith("lib/") and n.endswith(".so")}
    if actual!={"arm64-v8a"}:
        raise RuntimeError("Unexpected APK ABI set: "+str(actual))
    for item in roms:
        name="assets/db-guest-roms/"+item["name"]
        if members.count(name)!=1:raise RuntimeError("Missing or duplicate ROM: "+name)
        data=z.read(name)
        if len(data)!=item["bytes"] or hashlib.sha256(data).hexdigest()!=item["sha256"]:
            raise RuntimeError("Packaged ROM differs: "+name)
    firmware=json.loads((out/"firmware-inventory.json").read_text())["firmware"]
    for item in firmware:
        name="assets/db-guest-firmware/"+item["name"]
        if members.count(name)!=1:raise RuntimeError("Missing or duplicate firmware: "+name)
        info=z.getinfo(name)
        if info.file_size!=item["bytes"]:
            raise RuntimeError("Packaged firmware length differs: "+name)
        with z.open(info) as stream:
            if hashlib.file_digest(stream,"sha256").hexdigest()!=item["sha256"]:
                raise RuntimeError("Packaged firmware digest differs: "+name)
(out/"build-scope.json").write_text(json.dumps({
    "host_abi":"arm64-v8a","guest_arch":"aarch64",
    "expected_package":"com.headswap.desk.vmlab",
    "native_packaging_verified":True,"rom_assets_verified":len(roms),
    "firmware_assets_verified":len(firmware),"user_import_runtime_verified":False,
    "phone_runtime_verified":False,"stable_guest_boot_verified":False,
    "distribution_authorized":False,
    "note":"Debug-only explicit foreground ARM64 phone LAB gate; no phone execution or combined APK upload in CI."
},indent=2)+"\n")
PY
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:?Android SDK required}}"
signer="$(find "$sdk/build-tools" -type f -name apksigner | sort -V | tail -1)"
aapt="$(find "$sdk/build-tools" -type f -name aapt | sort -V | tail -1)"
test -x "$signer" && test -x "$aapt"
"$signer" verify --verbose --print-certs "$apk" > "$evidence/apk-signature.txt"
"$aapt" dump badging "$apk" > "$evidence/apk-metadata.txt"
grep -Fq "package: name='com.headswap.desk.vmlab'" "$evidence/apk-metadata.txt"
grep -Fq "targetSdkVersion:'37'" "$evidence/apk-metadata.txt"
"$aapt" dump xmltree "$apk" AndroidManifest.xml > "$evidence/apk-manifest.txt"
analyzer="$(find "$sdk/cmdline-tools" -type f -name apkanalyzer | sort -V | tail -1)"
test -x "$analyzer"
"$analyzer" manifest print "$apk" > "$evidence/merged-manifest.xml"
python3 tools/qube-lab/verify-phone-lab-manifest.py "$evidence/merged-manifest.xml" "$evidence/manifest-isolation.json"
echo "UNIFIED_ARM64_PHONE_HOST_BUILD_VERIFIED_NOT_EXECUTED"
