#!/usr/bin/env python3
"""Verified ROM transfer for a disposable x86_64 Android emulator only."""
import argparse
import hashlib
import pathlib
import re
import subprocess
import sys
import time

TARGET = "/sdcard/Download/Wayondroid-x86-LAB.vrom"
TEMP = TARGET + ".partial"
BLOCK = 1024 * 1024

def adb(*args, timeout=60):
    return subprocess.run(["adb", *args], capture_output=True, text=True,
                          errors="replace", timeout=timeout, check=True).stdout.strip()

def sha256(path):
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        while chunk := stream.read(BLOCK):
            digest.update(chunk)
    return digest.hexdigest()

def remote_exists(path):
    result = subprocess.run(["adb", "shell", "test", "-e", path],
                            capture_output=True, timeout=20)
    if result.returncode not in (0, 1):
        raise RuntimeError("Remote path check failed")
    return result.returncode == 0

def assert_device():
    lines = adb("devices").splitlines()[1:]
    active = [line.split() for line in lines if line.strip()]
    if len(active) != 1 or not re.fullmatch(r"emulator-\d+", active[0][0]) or active[0][1:] != ["device"]:
        raise RuntimeError("Expected one authorized disposable emulator")
    if (adb("shell", "getprop", "ro.kernel.qemu") != "1"
        or adb("shell", "getprop", "ro.product.cpu.abi") != "x86_64"
        or adb("shell", "getenforce") != "Enforcing"):
        raise RuntimeError("Expected enforcing x86_64 emulator")

def stage(path):
    assert_device()
    size = path.stat().st_size
    expected = sha256(path)
    if remote_exists(TARGET) or remote_exists(TEMP):
        raise RuntimeError("Existing target or partial file; require fresh emulator")
    adb("shell", "mkdir", "-p", "/sdcard/Download")
    available = adb("shell", "df", "-k", "/data").splitlines()[-1].split()
    if len(available) < 4 or not available[3].isdigit():
        raise RuntimeError("Cannot determine free storage")
    # Budget three ROM copies (staged, imported, provisioned) plus extraction and app data.
    needed = 3 * size + 2 * 1024**3
    free = int(available[3]) * 1024
    print("STAGING_BYTES=%d FREE_BYTES=%d REQUIRED_BYTES=%d" % (size, free, needed), flush=True)
    if free < needed:
        raise RuntimeError("Insufficient emulator data storage for staging and provisioning")
    for attempt in range(1, 3):
        try:
            assert_device()
            adb("push", str(path), TEMP, timeout=600)
            digest = adb("shell", "sha256sum", TEMP, timeout=180).split()
            if not digest or digest[0] != expected:
                raise RuntimeError("Transferred ROM digest mismatch")
            if remote_exists(TARGET):
                raise RuntimeError("Unexpected target appeared during transfer")
            adb("shell", "mv", TEMP, TARGET)
            print("GUEST_ROM_STAGED_SHA256=" + expected, flush=True)
            return
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired) as exc:
            # Output bounded diagnostic command failure, not generic exception type.
            raw = exc.stderr or exc.stdout or ""
            if isinstance(raw, bytes):
                raw = raw.decode("utf-8", errors="replace")
            print("TRANSFER_ATTEMPT_%d: %s %s" % (attempt, type(exc).__name__, raw[-1200:]), flush=True)
            if attempt == 2:
                raise
            assert_device()
            # Only remove our own partial file, never an existing final ROM or user data.
            if remote_exists(TEMP):
                adb("shell", "rm", "-f", TEMP)
            time.sleep(3)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("rom", type=pathlib.Path)
    parser.add_argument("--confirm-disposable-emulator", action="store_true")
    args = parser.parse_args()
    if not args.confirm_disposable_emulator:
        parser.error("Explicit disposable-emulator confirmation required")
    try:
        stage(args.rom.resolve(strict=True))
    except (OSError, RuntimeError, subprocess.SubprocessError) as exc:
        print("ROM_STAGE_FAILED: " + str(exc)[:600], file=sys.stderr)
        sys.exit(1)
