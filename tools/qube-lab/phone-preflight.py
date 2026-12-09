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

PACKAGE = "com.qubevm.main.lab"
UNIFIED_PACKAGE = "com.headswap.desk.vmlab"
MIN_AVAILABLE_KIB = 2621440
MIN_FREE_BYTES = 7_000_000_000
MIN_RAM_KIB = 6_000_000

def inspect(abi, sdk, qemu, enforcing, meminfo, df, package, profile="standalone", cpus=None):
    if profile not in ("standalone", "unified"):
        raise ValueError("Unknown LAB profile")
    ram = re.search(r"^MemTotal:\s+(\d+)\s+kB", meminfo, re.M)
    available = re.search(r"^MemAvailable:\s+(\d+)\s+kB", meminfo, re.M)
    rows = df.strip().splitlines()
    cells = rows[-1].split() if len(rows)==2 else []
    free = int(cells[3])*1024 if len(cells)>=6 and cells[-1]=="/data" and cells[3].isdigit() else None
    total = int(ram.group(1)) if ram else None
    avail = int(available.group(1)) if available else None
    expected_package = UNIFIED_PACKAGE if profile=="unified" else PACKAGE
    checks = {
        "physical_host": qemu in ("", "0"),
        "arm64_host": abi == "arm64-v8a",
        "supported_host_api": sdk.isdigit() and (int(sdk)==37 if profile=="unified" else int(sdk)>=30),
        "minimum_available_ram": avail is not None and avail>=MIN_AVAILABLE_KIB,
        "selinux_enforcing": enforcing == "Enforcing",
        "minimum_total_ram": total is not None and total>=MIN_RAM_KIB,
        "minimum_free_data_space": free is not None and free>=MIN_FREE_BYTES,
    }
    if profile=="unified":
        checks["minimum_online_cpus"] = type(cpus) is int and cpus>=2
    return {
        "profile":profile,"expected_lab_package":expected_package,"online_cpus":cpus,
        "scope":"Read-only phone preflight, not VM boot certification",
        "abi":abi, "sdk":sdk, "ram_total_kib":total,
        "ram_available_kib":avail,
        "data_free_bytes":free,
        "lab_package_present":package=="package:"+expected_package,
        "checks":checks, "preflight_pass":all(checks.values()),
        "boot_verified":False
    }

def cpu_count(value):
    seen=set()
    for item in value.split(","):
        m=re.fullmatch(r"(\d+)(?:-(\d+))?",item.strip())
        if not m:return None
        start,end=int(m[1]),int(m[2] or m[1])
        if not 0<=start<=end<256:return None
        group=set(range(start,end+1))
        if seen.intersection(group):return None
        seen.update(group)
    return len(seen)

def main(out, profile="standalone"):
    expected_package = UNIFIED_PACKAGE if profile=="unified" else PACKAGE
    def run(*cmd):
        return subprocess.run(["adb",*cmd],capture_output=True,text=True,check=True,timeout=20).stdout.strip()
    devices=[line.split() for line in run("devices","-l").splitlines()[1:] if line.strip()]
    if len(devices)!=1 or len(devices[0])<3 or devices[0][1]!="device" or not any(x.startswith("usb:") for x in devices[0][2:]):
        raise RuntimeError("Exactly one authorized USB device is required; no TCP or emulator targets")
    serial=devices[0][0]
    if ":" in serial or serial.startswith("emulator-"):
        raise RuntimeError("Network or emulator endpoint rejected")
    def shell(*cmd):return run("-s",serial,"shell",*cmd)
    report=inspect(shell("getprop","ro.product.cpu.abi"),shell("getprop","ro.build.version.sdk"),
                   shell("getprop","ro.kernel.qemu"),shell("getenforce"),
                   shell("cat","/proc/meminfo"),shell("df","-k","/data"),
                   ("\n".join(x for x in shell("pm","list","packages",expected_package).splitlines() if x=="package:"+expected_package)),
                   profile=profile, cpus=cpu_count(shell("cat","/sys/devices/system/cpu/online")))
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
    def test_bad_ram(self):self.assertFalse(self.baseline(meminfo="invalid")["preflight_pass"])
    def test_old_sdk(self):self.assertFalse(self.baseline(sdk="29")["preflight_pass"])
    def test_unified_api_gate(self):
        self.assertFalse(self.baseline(profile="unified",sdk="36",cpus=4)["preflight_pass"])
        self.assertTrue(self.baseline(profile="unified",sdk="37",cpus=4)["preflight_pass"])
    def test_unified_cpu_gate(self):
        self.assertFalse(self.baseline(profile="unified",cpus=1)["preflight_pass"])
        self.assertFalse(self.baseline(profile="unified",cpus=None)["preflight_pass"])
    def test_available_ram(self):
        self.assertFalse(self.baseline(meminfo="MemTotal: 8000000 kB\nMemAvailable: 1000000 kB")["preflight_pass"])
    def test_bad_df(self):
        self.assertFalse(self.baseline(df="header\ninvalid")["preflight_pass"])
    def test_package_exact_match(self):
        self.assertFalse(self.baseline(profile="unified",cpus=4,package="package:"+PACKAGE)["lab_package_present"])
        self.assertTrue(self.baseline(profile="unified",cpus=4,package="package:"+UNIFIED_PACKAGE)["lab_package_present"])
    def test_cpu_parser(self):
        self.assertEqual(cpu_count("0-3,6-7"),6)
        for value in ("", "0-3,2", "3-1", "0-999", "x"):
            self.assertIsNone(cpu_count(value))
    def test_no_personal_data(self):
        self.assertNotIn("serial",self.baseline())

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--self-test",action="store_true")
    p.add_argument("--out",default="phone-preflight.json")
    p.add_argument("--profile",choices=("standalone","unified"),default="standalone")
    a=p.parse_args()
    if a.self_test:unittest.main(argv=[__file__])
    else:raise SystemExit(main(a.out,a.profile))
