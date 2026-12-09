#!/usr/bin/env python3
"""Explicit, account-free Android guest runtime gate; never targets a phone."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import time
import unittest

APKS = (
    ("com.headswap.desk", "a57b00a6e9a7ade94935c93583866a9e840990b0c58092f97d8e0b673dd1db9c", "DriveBridge-0.6.20.apk"),
    ("com.drivebridge.launcher", "0ec7c231259d345b90bdb6558cdac774b0989178ea5a0e5104c2f4880e529b63", "DriveBridge-Launcher-v0.2.0.apk"),
)

def require(condition, message):
    if not condition:
        raise RuntimeError(message)

def validate_serial(serial):
    m = re.fullmatch(r"127\.0\.0\.1:([0-9]{1,5})", serial)
    require(m and 1024 <= int(m.group(1)) <= 65535, "Only an explicit isolated loopback guest endpoint is accepted")

def validate_guest(observed, fingerprint, abi):
    require(bool(fingerprint) and observed["fingerprint"] == fingerprint, "Pinned guest fingerprint mismatch")
    require(observed["abi"] == abi, "Guest ABI mismatch")
    require(observed["sdk"] == "37" and observed["release"] == "17", "Not verified Android 17 / API 37")
    require(observed["boot"] == "1", "Guest boot incomplete")
    require(observed["provisioned"] == "1" and observed["setup"] == "1", "Guest initial setup incomplete")

def component_from(output, pkg=None):
    lines = [s.strip() for s in output.splitlines()]
    candidates = [s for s in lines if re.fullmatch(r"[\w.]+/[\w.$]+", s)]
    require(len(candidates) == 1, "No unique resolved activity")
    component = candidates[0]
    require(pkg is None or component.split("/")[0] == pkg, "Resolved activity belongs to another package")
    return component

def resumed(output, pkg):
    return any(re.search(r"(?:^|[\s{=])" + re.escape(pkg) + r"/[\w.$]+", line) for line in output.splitlines()
               if re.search(r"\b(?:topResumedActivity|mResumedActivity)\b", line))

def run(*args, timeout=60, binary=False):
    p = subprocess.run(args, capture_output=True, check=True, timeout=timeout)
    return p.stdout if binary else p.stdout.decode("utf-8", errors="replace").strip()

def read_guest(shell):
    observed = {key:shell("getprop", prop) for key,prop in {
        "fingerprint":"ro.build.fingerprint", "abi":"ro.product.cpu.abi", "sdk":"ro.build.version.sdk",
        "release":"ro.build.version.release", "boot":"sys.boot_completed"}.items()}
    observed["provisioned"] = shell("settings","get","global","device_provisioned")
    observed["setup"] = shell("settings","get","secure","user_setup_complete")
    return observed

def probe(args):
    """Read-only observation. Never authorizes installation or pins its own identity."""
    validate_serial(args.serial)
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=False)
    report = {"scope":"Read-only lab guest observation", "boot_verified":False,
              "desktop_verified":False, "apps_verified":False}
    def adb(*cmd):
        return run("adb", "-s", args.serial, *cmd)
    try:
        require(adb("get-state") == "device", "Guest ADB is not authorized or ready")
        report["guest"] = {}
        report["commands"] = []
        # Keep each bounded read-only result even if adbd disconnects mid-probe.
        queries = {
            "fingerprint": ("getprop","ro.build.fingerprint"),
            "abi": ("getprop","ro.product.cpu.abi"),
            "sdk": ("getprop","ro.build.version.sdk"),
            "release": ("getprop","ro.build.version.release"),
            "boot": ("getprop","sys.boot_completed"),
            "provisioned": ("settings","get","global","device_provisioned"),
            "setup": ("settings","get","secure","user_setup_complete"),
        }
        for key, command in queries.items():
            entry = {"key":key}
            try:
                p = subprocess.run(["adb","-s",args.serial,"shell",*command],
                                   capture_output=True,text=True,timeout=6)
                entry.update(returncode=p.returncode,stdout=p.stdout.strip()[:500],stderr=p.stderr.strip()[:500])
                if p.returncode == 0:
                    report["guest"][key] = p.stdout.strip()
            except subprocess.TimeoutExpired:
                entry["error"] = "timeout"
            report["commands"].append(entry)
            (out/"report.json").write_text(json.dumps(report,indent=2)+"\\n")
        report["outcome"] = ("OBSERVED_IDENTITY_NOT_INDEPENDENTLY_PINNED" if len(report["guest"])==len(queries)
                             else "PARTIAL_ADB_READ_ONLY_OBSERVATION")
        require(len(report["guest"])==len(queries), "One or more guest read-only commands failed")
        print(json.dumps(report, indent=2))
    except Exception as exc:
        report["error"] = str(exc)[:500]
        raise
    finally:
        (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")

def verify(args):
    validate_serial(args.serial)
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=False)
    report = {"scope":"Isolated lab guest only; not phone-host integration or car certification", "boot_verified":False,
              "desktop_verified":False, "apps_verified":False, "apps":[]}
    def save():
        (out/"report.json").write_text(json.dumps(report, indent=2)+"\n")
    def adb(*cmd, **kw):
        return run("adb", "-s", args.serial, *cmd, **kw)
    def shell(*cmd):
        return adb("shell", *cmd)
    def capture(name):
        png = adb("exec-out", "screencap", "-p", binary=True)
        require(png.startswith(b"\x89PNG\r\n\x1a\n"), "Missing guest screenshot")
        (out/(name+".png")).write_bytes(png)
    save()
    try:
        require(adb("get-state") == "device", "Guest ADB is not authorized or ready")
        observed = read_guest(shell)
        report["guest"] = observed
        save()
        validate_guest(observed, args.fingerprint, args.abi)
        report["boot_verified"] = True
        home = component_from(shell("cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.HOME"))
        shell("input","keyevent","KEYCODE_HOME")
        time.sleep(3)
        activities = shell("dumpsys","activity","activities")
        require(resumed(activities,home.split("/")[0]), "Home activity not resumed")
        capture("desktop")
        report["desktop_verified"] = True
        report["home"] = home
        save()
        # Validate both APKs before installing either. Only published, pinned artifacts.
        files = []
        for pkg, expected, name in APKS:
            apk = pathlib.Path(args.apk_dir)/name
            with apk.open("rb") as stream:
                digest = hashlib.file_digest(stream,"sha256").hexdigest()
            require(digest == expected, "APK digest mismatch: "+name)
            signature = run(args.apksigner,"verify","--verbose","--print-certs",str(apk))
            (out/(name+".signature.txt")).write_text(signature+"\n")
            files.append((pkg,apk,digest))
        for pkg, apk, digest in files:
            require("package:"+pkg not in shell("pm","list","packages",pkg).splitlines(), "Expected clean lab guest: "+pkg)
            result = adb("install",str(apk),timeout=240)
            require(result.strip().endswith("Success"), "APK installation failed: "+pkg)
            require(shell("pm","path",pkg).startswith("package:"), "Installed package missing")
            launch = component_from(shell("cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",pkg),pkg)
            start = shell("am","start","-W","-n",launch)
            require(re.search(r"^Status:\s+ok\s*$",start,re.M), "Activity start failed: "+pkg)
            for _ in range(10):
                if resumed(shell("dumpsys","activity","activities"),pkg):
                    break
                time.sleep(2)
            else:
                capture(pkg+"-blocked")
                raise RuntimeError("App did not become foreground: "+pkg)
            capture(pkg)
            report["apps"].append({"package":pkg,"sha256":digest,"installed":True,"foreground_verified":True})
            save()
        report["apps_verified"] = True
        report["outcome"] = "BOOT_DESKTOP_AND_BOTH_APP_FOREGROUNDS_VERIFIED"
    except Exception as exc:
        report["error"] = str(exc)[:500]
        raise
    finally:
        save()

class GateTests(unittest.TestCase):
    def test_serial(self):
        validate_serial("127.0.0.1:15555")
        for invalid in ("emulator-5554","192.168.1.2:5555","localhost:5555","127.0.0.1:0","127.0.0.1:65536"):
            with self.assertRaises(RuntimeError):
                validate_serial(invalid)
    def test_guest(self):
        good={"fingerprint":"test","abi":"arm64-v8a","sdk":"37","release":"17","boot":"1","provisioned":"1","setup":"1"}
        validate_guest(good,"test","arm64-v8a")
        for key in good:
            with self.assertRaises(RuntimeError):
                validate_guest(dict(good,**{key:"wrong"}),"test","arm64-v8a")
    def test_read_guest_is_read_only(self):
        calls = []
        def shell(*args):
            calls.append(args)
            return "value"
        result = read_guest(shell)
        self.assertEqual(len(result),7)
        self.assertEqual(len(calls),7)
        self.assertTrue(all(c[0]=="getprop" or c[:2]==("settings","get") for c in calls))
    def test_component(self):
        self.assertEqual(component_from("priority=0\ncom.example/.Main","com.example"),"com.example/.Main")
        for text in ("No activity found","other/.Main","com.example/.Main\ncom.example/.Other"):
            with self.assertRaises(RuntimeError):
                component_from(text,"com.example")
    def test_resumed(self):
        self.assertTrue(resumed("topResumedActivity=ActivityRecord{abc u0 com.example/.Main t1}","com.example"))
        self.assertFalse(resumed("topResumedActivity=ActivityRecord{abc u0 other.com.example/.Main t1}","com.example"))
        self.assertFalse(resumed("mLastPausedActivity=com.example/.Main","com.example"))

if __name__ == "__main__":
    p=argparse.ArgumentParser(description=__doc__)
    modes=p.add_mutually_exclusive_group()
    modes.add_argument("--self-test",action="store_true")
    modes.add_argument("--probe-only",action="store_true")
    p.add_argument("--serial")
    p.add_argument("--fingerprint")
    p.add_argument("--abi",choices=("arm64-v8a","x86_64"))
    p.add_argument("--apk-dir")
    p.add_argument("--apksigner",default="apksigner")
    p.add_argument("--out")
    a=p.parse_args()
    if a.self_test:
        unittest.main(argv=[__file__])
    elif a.probe_only:
        if not all((a.serial,a.out)):
            p.error("probe requires explicit loopback guest endpoint and new evidence directory")
        probe(a)
    else:
        if not all((a.serial,a.fingerprint,a.abi,a.apk_dir,a.out)):
            p.error("runtime requires explicit guest endpoint, independently pinned fingerprint, ABI, APK directory, and new evidence directory")
        verify(a)
