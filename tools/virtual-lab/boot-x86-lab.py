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

def capture_evidence(stage):
    # Called only after the script has confirmed a disposable account-free emulator.
    folder = Path("boot-evidence")
    folder.mkdir(exist_ok=True)
    try:
        screenshot = subprocess.run(["adb", "exec-out", "screencap", "-p"], check=True, capture_output=True, timeout=20).stdout
        if screenshot.startswith(b"\x89PNG\r\n\x1a\n") and len(screenshot) < 16*1024*1024:
            (folder / (stage + ".png")).write_bytes(screenshot)
    except (OSError, subprocess.SubprocessError):
        pass
    # Capture only bounded diagnostic output from an account-free disposable emulator.
    try:
        raw = adb("logcat", "-d", "-b", "main", "-b", "system", "-b", "events", "-b", "crash", "-t", "4000", timeout=30)
        selected = [line for line in raw.splitlines() if re.search(r"lmkd|lowmemorykiller|low memory|phantom.process|PhantomProcess|am_kill|am_proc_died|oom_kill|out of memory|vine_helper|tawcroot|binderd|com\\.hexadecinull\\.vineos|SIGKILL", line, re.I)]
        (folder / (stage + "-host-events.txt")).write_text("\n".join(selected[-180:]) + "\n")
        for line in selected[-12:]:
            print("HOST_DIAG: " + line[:350], flush=True)
    except (OSError, subprocess.SubprocessError):
        pass
    try:
        mem = adb("shell", "cat", "/proc/meminfo")
        (folder / (stage + "-meminfo.txt")).write_text(mem + "\n")
        for line in mem.splitlines():
            if line.startswith(("MemTotal:", "MemAvailable:", "SwapFree:")):
                print("HOST_MEMORY: " + line, flush=True)
    except (OSError, subprocess.SubprocessError):
        pass
    try:
        exits = adb("shell", "dumpsys", "activity", "exit-info", PKG, timeout=20)
        (folder / (stage + "-exit-info.txt")).write_text(exits[-16384:] + "\n")
    except (OSError, subprocess.SubprocessError):
        pass
    try:
        # Restrict collection to the upstream app's single lab instance and fixed diagnostic files.
        dirs = adb("shell", "run-as", PKG, "ls", "-1", "files/instances").splitlines()
        ids = [d for d in dirs if re.fullmatch(r"[0-9a-fA-F-]{36}", d)]
        if len(ids) != 1:
            report["diagnostic_instance_count"] = len(ids)
            return
        base = "files/instances/" + ids[0] + "/rootless"
        report["diagnostic_instance_count"] = 1
        for name in ("prepare.log", "init.log", "binderd.log", "vine_wl.log", "vine_pulse.log", "vine_kumquat.log"):
            try:
                log = adb("shell", "run-as", PKG, "tail", "-c", "32768", base + "/logs/" + name, timeout=15)
                (folder / (stage + "-" + name)).write_text(log.replace(ids[0], "<instance>") + "\n")
                print("GUEST_LOG_PRESENT: " + name, flush=True)
            except subprocess.SubprocessError:
                pass
        report["instance_rootless_directory_exists"] = subprocess.run(["adb","shell","run-as",PKG,"test","-d",base],timeout=10).returncode == 0
    except (OSError, subprocess.SubprocessError):
        pass

def main():
    assert adb("shell","getprop","ro.kernel.qemu") == "1"
    assert adb("shell","getprop","ro.product.cpu.abi") == "x86_64"
    assert adb("shell","getenforce") == "Enforcing"
    assert not adb("shell","pm","list","packages",PKG)
    record("DISPOSABLE_X86_EMULATOR_VERIFIED")
    adb("install",sys.argv[1],timeout=180)
    record("UPSTREAM_APK_INSTALLED")
    subprocess.run([sys.executable, str(Path(__file__).with_name("stage-guest-rom.py")), sys.argv[2], "--confirm-disposable-emulator"], check=True, timeout=1800)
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
    # Android first-use immersive tutorial obscured the actual engine failure.
    tap("Got it", seconds=12, optional=True)
    capture_evidence("launch")
    # Debug app's own files only; use the exact boot marker documented by upstream.
    deadline = time.monotonic()+420
    next_ui = 0
    next_evidence = time.monotonic() + 60
    while time.monotonic()<deadline:
        marker = adb("shell","run-as",PKG,"find","files","-maxdepth","10","-type","f","-name","boot_completed")
        paths = [p for p in marker.splitlines() if p.endswith("/rootless/run/boot_completed")]
        if len(paths)==1:
            report["outcome"]="UPSTREAM_GUEST_BOOT_MARKER_OBSERVED"
            capture_evidence("boot-marker")
            record("GUEST_BOOT_MARKER_OBSERVED")
            return
        if time.monotonic() >= next_ui:
            next_ui = time.monotonic() + 30
            try:
                labels = [n.get("text", "") for n in nodes()]
            except (subprocess.SubprocessError, ET.ParseError):
                labels = []
            if any(x.startswith("Could not start ") for x in labels):
                capture_evidence("engine-error")
                report["engine_ui_error"] = True
                report["engine_error_labels"] = [x[:240] for x in labels if x.startswith(("Could not start ", "The rootless engine stopped", "Android stopped", "Preparing the rootfs failed"))]
                print("ENGINE_UI_ERROR: " + json.dumps(report["engine_error_labels"]), flush=True)
                raise RuntimeError("Upstream engine reports launch failure; inspect captured error screenshot and guest logs")
        if time.monotonic() >= next_evidence:
            next_evidence = time.monotonic() + 60
            capture_evidence("progress")
        time.sleep(5)
    raise RuntimeError("No unique guest boot marker within 420 seconds")

try:
    main()
except Exception as exc:
    report["error"] = str(exc) if isinstance(exc,RuntimeError) else type(exc).__name__
    if "DISPOSABLE_X86_EMULATOR_VERIFIED" in report["steps"]:
        capture_evidence("failure")
    # Only fixed labels and status counts in the JSON; screenshots/logs are limited to the disposable test.
    try:
        report["visible_known_labels"] = sorted({label for node in nodes() for label in (node.get("text"), node.get("content-desc")) if label in {"Instances", "ROMs", "New Instance", "Create Instance", "Start Waydroid x86 LAB", "Stop Waydroid x86 LAB", "Launch", "Stopped", "Running", "Booting…", "Error", "Back to instances", "Stop instance"}})
    except Exception:
        report["visible_known_labels"] = []
    if isinstance(exc, subprocess.CalledProcessError):
        report["command_exit_code"] = exc.returncode
        # Only account-free emulator command output; do not print environment or credentials.
        stderr = exc.stderr or ""
        if isinstance(stderr, bytes):
            stderr = stderr.decode("utf-8", errors="replace")
        report["command_stderr_tail"] = stderr[-1200:]
    record("STOPPED_WITHOUT_BOOT_EVIDENCE")
    sys.exit(1)
