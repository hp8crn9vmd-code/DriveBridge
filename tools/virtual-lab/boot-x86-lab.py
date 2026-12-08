#!/usr/bin/env python3
"""Attempt real guest boot through upstream public UI on a disposable x86_64 emulator."""
import json
import re
import subprocess
import time
import xml.etree.ElementTree as ET
from pathlib import Path
import sys

PKG = "com.hexadecinull.vineos.debug"
ROM = "Wayondroid-x86-LAB.vrom"
report = {"scope": "x86_64 emulator only", "steps": [], "outcome": "NOT_BOOTED"}
out = Path("boot-report.json")

def adb(*args, timeout=45):
    return subprocess.run(["adb", *args], check=True, capture_output=True, text=True, timeout=timeout).stdout.strip()

def record(step):
    report["steps"].append(step)
    print(step, flush=True)
    out.write_text(json.dumps(report, indent=2) + "\n")

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/drivebridge-lab-ui.xml", timeout=30)
    return list(ET.fromstring(adb("shell", "cat", "/sdcard/drivebridge-lab-ui.xml")).iter("node"))

def tap(label, seconds=40, optional=False, swipe=False):
    until = time.monotonic() + seconds
    scrolled = False
    while time.monotonic() < until:
        try:
            matches = set()
            for node in nodes():
                if node.get("enabled") == "true" and label in (node.get("text"), node.get("content-desc")):
                    r = re.findall(r"\d+", node.get("bounds", ""))
                    if len(r) == 4:
                        x1,y1,x2,y2 = map(int,r)
                        if x2>x1 and y2>y1: matches.add(((x1+x2)//2,(y1+y2)//2))
            if len(matches) == 1:
                x,y = matches.pop()
                adb("shell","input","tap",str(x),str(y))
                record("UI_TAP: "+label)
                time.sleep(2)
                return True
            if swipe and not scrolled and not matches:
                size = re.findall(r"(\d+)x(\d+)", adb("shell","wm","size"))[-1]
                w,h = map(int,size)
                adb("shell","input","swipe",str(w//2),str(int(h*.75)),str(w//2),str(int(h*.35)),"450")
                scrolled=True
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(2)
    if optional: return False
    raise RuntimeError("Required unique enabled UI label not observed: "+label)

def main():
    assert adb("shell","getprop","ro.kernel.qemu") == "1"
    assert adb("shell","getprop","ro.product.cpu.abi") == "x86_64"
    assert adb("shell","getenforce") == "Enforcing"
    assert not adb("shell","pm","list","packages",PKG)
    record("DISPOSABLE_X86_EMULATOR_VERIFIED")
    adb("install",sys.argv[1],timeout=180)
    record("UPSTREAM_APK_INSTALLED")
    adb("push",sys.argv[2],"/sdcard/Download/"+ROM,timeout=600)
    record("GUEST_ROM_STAGED")
    adb("shell","am","start","-n",PKG+"/com.hexadecinull.vineos.MainActivity")
    record("APP_LAUNCH_REQUESTED")
    tap("Don't allow", seconds=8, optional=True)
    tap("ROMs")
    tap("Import a .vrom file from storage")
    if not tap(ROM,seconds=12,optional=True):
        tap("Show roots",seconds=15,optional=True)
        tap("Downloads")
        tap(ROM)
    tap("Waydroid x86 LAB",seconds=180)
    tap("Create Instance")
    tap("Create Instance",seconds=90,swipe=True)
    # Home card repeats the instance name as its ROM label; use its distinct
    # accessible play button, not ambiguous name coordinates.
    tap("Start Waydroid x86 LAB",seconds=210)
    record("GUEST_LAUNCH_REQUESTED")
    # Debug app's own files only; use the exact boot marker documented by upstream.
    deadline = time.monotonic()+420
    while time.monotonic()<deadline:
        marker = adb("shell","run-as",PKG,"find","files","-maxdepth","10","-type","f","-name","boot_completed")
        paths = [p for p in marker.splitlines() if p.endswith("/rootless/run/boot_completed")]
        if len(paths)==1:
            report["outcome"]="UPSTREAM_GUEST_BOOT_MARKER_OBSERVED"
            record("GUEST_BOOT_MARKER_OBSERVED")
            return
        time.sleep(5)
    raise RuntimeError("No unique guest boot marker within 420 seconds")

try:
    main()
except Exception as exc:
    report["error"] = str(exc) if isinstance(exc,RuntimeError) else type(exc).__name__
    # Only fixed labels and status counts, never full UI text or device identifiers.
    try:
        report["visible_known_labels"] = sorted({label for node in nodes() for label in (node.get("text"), node.get("content-desc")) if label in {"Instances", "ROMs", "New Instance", "Create Instance", "Start Waydroid x86 LAB", "Stop Waydroid x86 LAB", "Launch", "Stopped", "Running", "Booting…", "Error", "Back to instances", "Stop instance"}})
    except Exception:
        report["visible_known_labels"] = []
    record("STOPPED_WITHOUT_BOOT_EVIDENCE")
    sys.exit(1)
