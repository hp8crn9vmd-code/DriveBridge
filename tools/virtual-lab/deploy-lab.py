#!/usr/bin/env python3
"""Install the verified upstream lab APK and stage the verified guest ROM on a disposable ARM64 Android device."""
import argparse
import hashlib
import json
import pathlib
import subprocess
import sys
import zipfile

PACKAGE = "com.hexadecinull.vineos.debug"
ACTIVITY = PACKAGE + "/com.hexadecinull.vineos.MainActivity"
APK = "Wayondroid-upstream-lab.apk"
ROM = "Wayondroid-VANILLA-LAB.vrom"
REMOTE = "/sdcard/Download/" + ROM
EXPECTED = {
    "system.img": (1633239040, "890bb709c06c68e95f7d35809996f3142bac67db741fc824b5f8617b0f5c13dd"),
    "vendor.img": (235610112, "ad424225175307bbdd098b777962f05d208794bac67b9c1771ee1a2078fd4cc6"),
}
BLOCK = 1024 * 1024

def sha(stream):
    h = hashlib.sha256()
    while chunk := stream.read(BLOCK):
        h.update(chunk)
    return h.hexdigest()

def verify_kit(root):
    expected = []
    for line in (root / "SHA256SUMS.txt").read_text().splitlines():
        parts = line.split(maxsplit=1)
        if len(parts) == 2 and parts[1].lstrip("*") == APK:
            expected.append(parts[0])
    if len(expected) != 1:
        raise ValueError("Missing or ambiguous APK digest")
    with (root / APK).open("rb") as source:
        if sha(source) != expected[0]:
            raise ValueError("APK SHA-256 mismatch")
    print("APK matches build manifest.")

def verify_rom(path):
    with zipfile.ZipFile(path) as z:
        if sorted(z.namelist()) != ["manifest.json", "system.img", "vendor.img"]:
            raise ValueError("Unexpected ROM entries")
        if z.getinfo("manifest.json").file_size > 4096:
            raise ValueError("Oversized manifest")
        m = json.loads(z.read("manifest.json"))
        if m.get("kind") != "waydroid" or m.get("apiLevel") != 33 or m.get("supportedAbis") != ["arm64-v8a"]:
            raise ValueError("Unexpected guest manifest")
        for name, (size, digest) in EXPECTED.items():
            if z.getinfo(name).file_size != size or m.get("sha256", {}).get(name) != digest:
                raise ValueError("Unexpected image metadata: " + name)
            with z.open(name) as source:
                if sha(source) != digest:
                    raise ValueError("Image digest mismatch: " + name)
    print("ROM matches both verified official images.")

def run(*args, timeout=60):
    return subprocess.run(args, capture_output=True, text=True, timeout=timeout, check=True).stdout.strip()

def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--kit", type=pathlib.Path, default=pathlib.Path(__file__).resolve().parent)
    p.add_argument("--confirm-disposable-device", action="store_true",
                   help="Explicitly confirm an authorized account-free test device, not a daily-use phone")
    p.add_argument("--verify-only", action="store_true", help="Verify local APK and ROM only; do not access ADB")
    args = p.parse_args()
    root = args.kit.resolve()
    verify_kit(root)
    rom = root / ROM
    if not rom.exists():
        p.error("Prepare the ROM first: python3 prepare-rom.py " + ROM)
    verify_rom(rom)
    if args.verify_only:
        return
    if not args.confirm_disposable_device:
        p.error("Installation requires --confirm-disposable-device")
    devices = [line.split() for line in run("adb", "devices").splitlines()[1:] if line.strip()]
    if len(devices) != 1 or len(devices[0]) < 2 or devices[0][1] != "device":
        p.error("Connect exactly one authorized Android test device")
    adb = ("adb", "-s", devices[0][0])
    abi = run(*adb, "shell", "getprop", "ro.product.cpu.abi")
    sdk = run(*adb, "shell", "getprop", "ro.build.version.sdk")
    if abi != "arm64-v8a" or not sdk.isdecimal() or int(sdk) < 33:
        p.error("Expected ARM64 Android 13 or newer")
    if run(*adb, "shell", "getenforce") != "Enforcing":
        p.error("SELinux must remain enforcing")
    # Avoid overwriting any existing installation or guest data.
    present = run(*adb, "shell", "pm", "list", "packages", PACKAGE)
    if "package:" + PACKAGE in present.splitlines():
        p.error("Existing lab app detected; use a fresh disposable device")
    remote_status = subprocess.run([*adb, "shell", "test", "-e", REMOTE], check=False, timeout=20)
    if remote_status.returncode != 1:
        p.error("Cannot establish that the target ROM path is unused")
    free = run(*adb, "shell", "df", "-k", "/data").splitlines()[-1].split()
    if len(free) < 4 or not free[3].isdigit() or int(free[3]) < 10 * 1024**2:
        p.error("Need at least 10 GiB free on device; actual guest consumption may be higher")
    print("Installing lab APK and copying ROM. No permissions or accounts will be changed.", flush=True)
    subprocess.run([*adb, "install", str(root / APK)], check=True, timeout=180)
    subprocess.run([*adb, "push", str(rom), REMOTE], check=True, timeout=900)
    remote_hash = run(*adb, "shell", "sha256sum", REMOTE, timeout=180).split()
    with rom.open("rb") as source:
        if not remote_hash or remote_hash[0] != sha(source):
            raise ValueError("Device copy digest mismatch")
    print(run(*adb, "shell", "am", "start", "-n", ACTIVITY))
    print("STAGED_NOT_BOOTED: In Wayondroid, use ROMs > Import, select the ROM from Downloads, create an instance and start it in rootless mode. Observe boot manually. No Google account.")
    print("If any operation fails, partial installation or copied files may remain; no automatic uninstall or deletion is performed.")

if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, subprocess.SubprocessError, zipfile.BadZipFile) as exc:
        print("Lab preparation failed: " + type(exc).__name__, file=sys.stderr)
        sys.exit(1)
