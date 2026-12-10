#!/usr/bin/env python3
"""Read-only physical phone readiness check for the isolated ARM64 LAB.
Requires explicit USB ADB authorization. No installation or settings changes.
Never prints a serial, personal identifiers, installed app inventory or full logcat.
"""
import argparse
import json
import pathlib
import re
import subprocess
import unittest

PACKAGE = "com.drivebridge.launcher.guestvmlab"
MIN_HOST_SDK = 33  # Launcher lab APK minSdkVersion.
MIN_FREE_BYTES = 7_000_000_000
MIN_RAM_KIB = 6_000_000

def inspect(abi, sdk, qemu, enforcing, meminfo, df, package, page_size=""):
    ram = re.search(r"^MemTotal:\s+(\d+)\s+kB", meminfo, re.M)
    available = re.search(r"^MemAvailable:\s+(\d+)\s+kB", meminfo, re.M)
    rows = df.splitlines()
    fields = rows[1].split() if len(rows) == 2 else []
    free = int(fields[3]) * 1024 if len(fields) >= 6 and fields[3].isdigit() else None
    total = int(ram.group(1)) if ram else None
    checks = {
        "physical_host": qemu in ("", "0"),
        "arm64_host": abi == "arm64-v8a",
        "android_api_at_least_33": sdk.isdigit() and int(sdk)>=MIN_HOST_SDK,
        "selinux_enforcing": enforcing == "Enforcing",
        "minimum_total_ram": total is not None and total>=MIN_RAM_KIB,
        "minimum_free_data_space": free is not None and free>=MIN_FREE_BYTES,
    }
    return {
        "scope":"Read-only phone preflight, not VM boot certification",
        "abi":abi, "sdk":sdk, "ram_total_kib":total,
        "ram_available_kib":int(available.group(1)) if available else None,
        "host_page_size_bytes":int(page_size) if re.fullmatch(r"[0-9]{4,6}", page_size) else None,
        "data_free_bytes":free,
        "lab_package_present":package.startswith("package:"),
        "checks":checks, "preflight_pass":all(checks.values()),
        "boot_verified":False
    }

def main(out):
    def run(*cmd):
        return subprocess.run(["adb",*cmd],capture_output=True,text=True,check=True,timeout=20).stdout.strip()
    devices=[line.split() for line in run("devices","-l").splitlines()[1:] if line.strip()]
    if len(devices)!=1 or len(devices[0])<3 or devices[0][1]!="device" or not any(x.startswith("usb:") for x in devices[0][2:]):
        raise RuntimeError("Exactly one authorized USB device is required; no TCP or emulator targets")
    serial=devices[0][0]
    if ":" in serial or serial.startswith("emulator-"):
        raise RuntimeError("Network or emulator endpoint rejected")
    def shell(*cmd):return run("-s",serial,"shell",*cmd)
    try:
        page_size = shell("getconf", "PAGE_SIZE")
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
        page_size = ""
    report=inspect(shell("getprop","ro.product.cpu.abi"),shell("getprop","ro.build.version.sdk"),
                   shell("getprop","ro.kernel.qemu"),shell("getenforce"),
                   shell("cat","/proc/meminfo"),shell("df","-k","/data"),
                   ("\n".join(x for x in shell("pm","list","packages",PACKAGE).splitlines() if x=="package:"+PACKAGE)),
                   page_size)
    with pathlib.Path(out).open("x") as f:
        json.dump(report,f,indent=2); f.write("\n")
    print(json.dumps(report,indent=2))
    return 0 if report["preflight_pass"] else 2

class Tests(unittest.TestCase):
    def baseline(self,**overrides):
        data=dict(abi="arm64-v8a",sdk="37",qemu="0",enforcing="Enforcing",
                  meminfo="MemTotal: 8000000 kB\nMemAvailable: 4000000 kB",
                  df="Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/block 30000000 10000000 20000000 34% /data",package="")
        return inspect(**dict(data,**overrides))
    def test_ready(self):
        self.assertTrue(self.baseline()["preflight_pass"])
        self.assertFalse(self.baseline()["boot_verified"])
    def test_wrong_abi(self):self.assertFalse(self.baseline(abi="x86_64")["preflight_pass"])
    def test_emulator(self):self.assertFalse(self.baseline(qemu="1")["preflight_pass"])
    def test_permissive(self):self.assertFalse(self.baseline(enforcing="Permissive")["preflight_pass"])
    def test_low_storage(self):self.assertFalse(self.baseline(df="Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/block 1000000 900000 100000 90% /data")["preflight_pass"])
    def test_malformed_storage(self):
        result = self.baseline(df="Filesystem 1K-blocks Used Available Use% Mounted on\n/dev/block")
        self.assertIsNone(result["data_free_bytes"])
        self.assertFalse(result["preflight_pass"])
    def test_page_size_observation(self):
        self.assertEqual(self.baseline(page_size="16384")["host_page_size_bytes"], 16384)
        result = self.baseline(page_size="unavailable")
        self.assertIsNone(result["host_page_size_bytes"])
        self.assertTrue(result["preflight_pass"])
    def test_bad_ram(self):self.assertFalse(self.baseline(meminfo="invalid")["preflight_pass"])
    def test_host_sdk_boundary(self):
        self.assertFalse(self.baseline(sdk="32")["preflight_pass"])
        self.assertTrue(self.baseline(sdk="33")["preflight_pass"])
    def test_no_personal_data(self):
        self.assertNotIn("serial",self.baseline())

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--self-test",action="store_true")
    p.add_argument("--out",default="phone-preflight.json")
    a=p.parse_args()
    if a.self_test:unittest.main(argv=[__file__])
    else:raise SystemExit(main(a.out))
