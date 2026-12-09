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
    require(observed.get("selinux") == "Enforcing", "Guest SELinux enforcement not verified")

def component_from(output, pkg=None):
    lines = [s.strip() for s in output.splitlines()]
    candidates = [s for s in lines if re.fullmatch(r"[\w.]+/[\w.$]+", s)]
    require(len(candidates) == 1, "No unique resolved activity")
    component = candidates[0]
    require(pkg is None or component.split("/")[0] == pkg, "Resolved activity belongs to another package")
    return component

def normalize_component(component):
    package, activity = component.split("/", 1)
    return package + "/" + (package + activity if activity.startswith(".") else activity)


def foreground_activity(output, package, component=None):
    """Return a component only when focus and top-resumed refer to the same record."""
    records = {"mFocusedApp": set(), "topResumedActivity": set()}
    for field, record_id, user, activity in re.findall(
        r"^\s*(mFocusedApp|topResumedActivity)=ActivityRecord\{([0-9a-f]+) "
        r"(u\d+) ([\w.]+/[\w.$]+)(?:\s|\})",
        output,
        re.MULTILINE,
    ):
        records[field].add((record_id, user, normalize_component(activity)))
    focused = records["mFocusedApp"]
    if len(focused) != 1 or focused != records["topResumedActivity"]:
        return None
    activity = next(iter(focused))[2]
    if activity.split("/", 1)[0] != package:
        return None
    if component is not None and activity != normalize_component(component):
        return None
    return activity

def run(*args, timeout=60, binary=False):
    p = subprocess.run(args, capture_output=True, check=True, timeout=timeout)
    return p.stdout if binary else p.stdout.decode("utf-8", errors="replace").strip()

GUEST_QUERIES = {
    "fingerprint": ("getprop", "ro.build.fingerprint"),
    "abi": ("getprop", "ro.product.cpu.abi"),
    "sdk": ("getprop", "ro.build.version.sdk"),
    "release": ("getprop", "ro.build.version.release"),
    "boot": ("getprop", "sys.boot_completed"),
    "provisioned": ("settings", "get", "global", "device_provisioned"),
    "setup": ("settings", "get", "secure", "user_setup_complete"),
    "selinux": ("getenforce",),
}


def read_guest(shell):
    return {key: shell(*command) for key, command in GUEST_QUERIES.items()}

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
        for key, command in GUEST_QUERIES.items():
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
            (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
        report["outcome"] = ("OBSERVED_IDENTITY_NOT_INDEPENDENTLY_PINNED" if len(report["guest"])==len(GUEST_QUERIES)
                             else "PARTIAL_ADB_READ_ONLY_OBSERVATION")
        require(len(report["guest"])==len(GUEST_QUERIES), "One or more guest read-only commands failed")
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
        require(foreground_activity(activities,home.split("/")[0],home), "Resolved home is not the focused activity")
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
            require(result.splitlines() and result.splitlines()[-1] == "Success", "APK installation failed: "+pkg)
            require(shell("pm","path",pkg).startswith("package:"), "Installed package missing")
            launch = component_from(shell("cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",pkg),pkg)
            start = shell("am","start","-W","-n",launch)
            require(re.search(r"^Status:\s+ok\s*$",start,re.M), "Activity start failed: "+pkg)
            for _ in range(10):
                activity = foreground_activity(shell("dumpsys","activity","activities"),pkg)
                if activity:
                    break
                time.sleep(2)
            else:
                capture(pkg+"-blocked")
                raise RuntimeError("App did not become foreground: "+pkg)
            capture(pkg)
            report["apps"].append({"package":pkg,"sha256":digest,"installed":True,
                                   "foreground_activity":activity,"foreground_verified":True})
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
        good={"fingerprint":"test","abi":"arm64-v8a","sdk":"37","release":"17","boot":"1",
              "provisioned":"1","setup":"1","selinux":"Enforcing"}
        validate_guest(good,"test","arm64-v8a")
        for key in good:
            with self.assertRaises(RuntimeError):
                validate_guest(dict(good,**{key:"wrong"}),"test","arm64-v8a")
        for mode in ("Permissive", "Disabled", None):
            with self.assertRaisesRegex(RuntimeError, "Guest SELinux enforcement"):
                validate_guest(dict(good, selinux=mode),"test","arm64-v8a")
        del good["selinux"]
        with self.assertRaisesRegex(RuntimeError, "Guest SELinux enforcement"):
            validate_guest(good,"test","arm64-v8a")
    def test_read_guest_is_read_only(self):
        calls = []
        def shell(*args):
            calls.append(args)
            return "value"
        result = read_guest(shell)
        self.assertEqual(len(result),8)
        self.assertEqual(len(calls),8)
        self.assertTrue(all(c[0]=="getprop" or c[:2]==("settings","get") or c==("getenforce",) for c in calls))
    def test_component(self):
        self.assertEqual(component_from("priority=0\ncom.example/.Main","com.example"),"com.example/.Main")
        for text in ("No activity found","other/.Main","com.example/.Main\ncom.example/.Other"):
            with self.assertRaises(RuntimeError):
                component_from(text,"com.example")
    def test_focused_resumed_component(self):
        snapshot = ("  mFocusedApp=ActivityRecord{abc u0 com.example/.Main t1}\n"
                    "    topResumedActivity=ActivityRecord{abc u0 com.example/com.example.Main t1}")
        self.assertEqual(foreground_activity(snapshot, "com.example", "com.example/.Main"),
                         "com.example/com.example.Main")
        self.assertIsNone(foreground_activity(snapshot, "com.example", "com.example/.Other"))
        self.assertIsNone(foreground_activity(snapshot, "example"))

    def test_nonforeground_records_are_rejected(self):
        focused = "mFocusedApp=ActivityRecord{abc u0 com.example/.Main t1}"
        for snapshot in (
            focused,
            focused + "\nmResumedActivity=ActivityRecord{abc u0 com.example/.Main t1}",
            focused + "\ntopResumedActivity=ActivityRecord{def u0 com.example/.Main t1}",
            focused + "\ntopResumedActivity=ActivityRecord{abc u10 com.example/.Main t1}",
            focused + "\ntopResumedActivity=ActivityRecord{def u0 other/.Main t2}",
        ):
            with self.subTest(snapshot=snapshot):
                self.assertIsNone(foreground_activity(snapshot, "com.example"))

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
