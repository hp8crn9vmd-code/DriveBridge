#!/usr/bin/env python3
"""Two-phase cold-boot evidence for a disposable, independently pinned Android guest.

Run prepare only after the APK/runtime gate passes. Stop the VM normally,
restart with the SAME writable disks, then run verify with the prepare report.
No reboot command, root, security changes, or phone target is used.
"""
import argparse
import hashlib
import importlib.util
import json
import pathlib
import re
import secrets
import tempfile
import unittest
from unittest.mock import Mock

spec = importlib.util.spec_from_file_location("guest_runtime", pathlib.Path(__file__).with_name("verify-guest-runtime.py"))
runtime = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runtime)
require = runtime.require
TOKEN = re.compile(r"[0-9a-f]{64}")
BOOT = re.compile(r"[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}")

def marker_path(token):
    require(TOKEN.fullmatch(token) is not None, "Invalid marker token")
    return "/data/local/tmp/db-coldboot-" + token

def identity(shell, fingerprint, abi):
    guest = runtime.read_guest(shell)
    runtime.validate_guest(guest, fingerprint, abi)
    boot = shell("cat", "/proc/sys/kernel/random/boot_id")
    require(BOOT.fullmatch(boot) is not None, "Invalid or unavailable kernel boot ID")
    return guest, boot

def installed_digests(shell):
    observed = {}
    for package, expected, _ in runtime.APKS:
        paths = shell("pm", "path", package).splitlines()
        # These pinned artifacts are standalone APKs, not split APK sets.
        require(len(paths) == 1 and paths[0].startswith("package:/"), "Missing or split package: " + package)
        path = paths[0][8:]
        require(re.fullmatch(r"/[A-Za-z0-9_./=+-]+", path) is not None, "Unexpected package path")
        digest = shell("sha256sum", path).split()
        require(bool(digest) and digest[0] == expected, "Installed APK digest mismatch: " + package)
        observed[package] = digest[0]
    return observed

def validate_after(before, guest, boot, digests, marker):
    require(before.get("phase") == "prepared", "Invalid prepare evidence")
    require(before["guest"]["fingerprint"] == guest["fingerprint"] and before["guest"]["abi"] == guest["abi"],
            "Guest identity changed")
    require(before["guest"].get("selinux") == guest.get("selinux") == "Enforcing",
            "Guest SELinux enforcement must be observed on both boots")
    require(BOOT.fullmatch(before["boot_id"]) is not None and BOOT.fullmatch(boot) is not None,
            "Invalid boot IDs")
    require(before["boot_id"] != boot, "Kernel did not restart")
    require(before["packages"] == digests and len(digests) == len(runtime.APKS), "Installed APKs changed")
    require(marker == before["token"], "Persistent marker missing or changed")

def execute(args):
    runtime.validate_serial(args.serial)
    out = pathlib.Path(args.out)
    out.mkdir(parents=True, exist_ok=False)
    report = {"scope":"Disposable lab guest; shell-owned data and installed APKs only",
              "phase":args.phase,"persistent_storage_verified":False,
              "app_private_data_verified":False,"host_process_restart_verified":False}
    def save():
        (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
    def adb(*cmd):
        return runtime.run("adb","-s",args.serial,*cmd,timeout=30)
    def shell(*cmd):
        return adb("shell",*cmd)
    save()
    try:
        require(adb("get-state") == "device", "Guest ADB not authorized")
        guest, boot = identity(shell,args.fingerprint,args.abi)
        report.update(guest=guest,boot_id=boot)
        save()
        digests = installed_digests(shell)
        report["packages"] = digests
        if args.phase == "prepare":
            token = secrets.token_hex(32)
            path = marker_path(token)
            with tempfile.TemporaryDirectory() as tmp:
                local = pathlib.Path(tmp)/"marker"
                local.write_text(token)
                adb("push",str(local),path)
            shell("sync")
            require(shell("cat",path)==token,"Marker readback failed")
            report.update(token=token,phase="prepared")
        else:
            before = json.loads(pathlib.Path(args.before).read_text())
            token = before["token"]
            path = marker_path(token)
            validate_after(before,guest,boot,digests,shell("cat",path))
            report["persistent_storage_verified"] = True
            report["phase"] = "verified_after_kernel_restart"
            report["previous_boot_id"] = before["boot_id"]
            # A kernel boot ID proves a guest restart, not a host process restart.
            # The external VM lifecycle log must independently establish cold boot.
            save()
            shell("rm","--",path)
            shell("sync")
            report["marker_cleanup"] = True
    except Exception as exc:
        report["error"] = str(exc)[:500]
        raise
    finally:
        save()

class Tests(unittest.TestCase):
    def setUp(self):
        self.guest={"fingerprint":"pin","abi":"arm64-v8a","selinux":"Enforcing"}
        self.boot="11111111-1111-1111-1111-111111111111"
        self.new="22222222-2222-2222-2222-222222222222"
        self.packages={pkg:digest for pkg,digest,_ in runtime.APKS}
        self.token="a"*64
        self.before=dict(phase="prepared",guest=self.guest,boot_id=self.boot,packages=self.packages,token=self.token)
    def check(self, **kw):
        values=dict(before=self.before,guest=self.guest,boot=self.new,digests=self.packages,marker=self.token)
        values.update(kw)
        validate_after(**values)
    def test_valid_restart(self):
        self.check()
    def test_same_boot_rejected(self):
        with self.assertRaises(RuntimeError): self.check(boot=self.boot)
    def test_missing_marker_rejected(self):
        with self.assertRaises(RuntimeError): self.check(marker="")
    def test_changed_package_rejected(self):
        with self.assertRaises(RuntimeError): self.check(digests={})
    def test_changed_identity_rejected(self):
        with self.assertRaises(RuntimeError): self.check(guest={"fingerprint":"other","abi":"arm64-v8a"})
    def test_unprepared_report_rejected(self):
        with self.assertRaises(RuntimeError): self.check(before=dict(self.before,phase="prepare"))
    def test_unverified_selinux_before_or_after_rejected(self):
        for mode in ("Permissive", "Disabled", None):
            non_enforcing = dict(self.guest, selinux=mode)
            with self.assertRaisesRegex(RuntimeError, "SELinux enforcement"):
                self.check(guest=non_enforcing)
            with self.assertRaisesRegex(RuntimeError, "SELinux enforcement"):
                self.check(before=dict(self.before, guest=non_enforcing))
    def test_marker_path_guard(self):
        self.assertEqual(marker_path(self.token),"/data/local/tmp/db-coldboot-"+self.token)
        for value in ("../file",";reboot","a"*63):
            with self.assertRaises(RuntimeError): marker_path(value)
    def test_installed_apks_exact(self):
        def shell(*args):
            if args[0]=="pm": return "package:/data/app/"+args[-1]+"/base.apk"
            return self.packages[args[1].split("/")[-2]]+"  "+args[1]
        self.assertEqual(installed_digests(shell),self.packages)
    def test_wrong_apk_digest(self):
        shell=Mock(side_effect=["package:/data/app/base.apk","0"*64+"  /data/app/base.apk"])
        with self.assertRaises(RuntimeError): installed_digests(shell)
    def test_missing_apk(self):
        with self.assertRaises(RuntimeError): installed_digests(lambda *args:"")

if __name__=="__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--self-test",action="store_true")
    p.add_argument("--phase",choices=("prepare","verify"))
    p.add_argument("--serial")
    p.add_argument("--fingerprint")
    p.add_argument("--abi",choices=("arm64-v8a","x86_64"))
    p.add_argument("--out")
    p.add_argument("--before")
    a=p.parse_args()
    if a.self_test:
        unittest.main(argv=[__file__],verbosity=2)
    else:
        if not all((a.phase,a.serial,a.fingerprint,a.abi,a.out)) or (a.phase=="verify" and not a.before):
            p.error("Explicit phase, isolated serial, pinned identity, output and verify-phase prepare evidence required")
        execute(a)
