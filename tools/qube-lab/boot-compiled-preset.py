#!/usr/bin/env python3
"""Exercise the compiled DriveBridge preset and attempt actual guest boot; x86 feasibility only."""
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.qubevm.main.lab"
ISO = "Bliss-v16.9.7-x86_64-OFFICIAL-foss-20240911.iso"
SHA = "0f38520bd2bd43e1426a03ee5a8235bbddafb77ec9e6ff6b2670234e23360adc"
OUT = pathlib.Path("qube-preset-evidence")
OUT.mkdir(exist_ok=True)
report = {"steps": [], "boot_verified": False, "scope": "disposable x86_64 emulator; no accounts; no root; no production certification"}
def adb(*args, timeout=60):
    return subprocess.run(["adb", *args], check=True, text=True, capture_output=True, timeout=timeout).stdout.strip()
def record(step):
    report["steps"].append(step)
    (OUT / "report.json").write_text(json.dumps(report, indent=2) + "\n")
    print(step, flush=True)
def capture(name):
    try:
        png = subprocess.run(["adb","exec-out","screencap","-p"],check=True,capture_output=True,timeout=20).stdout
        if png.startswith(b"\x89PNG\r\n\x1a\n"):
            (OUT/(name+".png")).write_bytes(png)
    except subprocess.SubprocessError:
        pass
    try:
        raw = adb("logcat","-d","-b","main","-b","system","-b","crash","-t","3000",timeout=30)
        lines = [l for l in raw.splitlines() if re.search(r"qube|qemu|FATAL EXCEPTION|Fatal signal|lowmemorykiller|PhantomProcess",l,re.I)]
        (OUT/(name+"-events.txt")).write_text("\n".join(lines[-150:])+"\n")
    except subprocess.SubprocessError:
        pass
def nodes():
    adb("shell","uiautomator","dump","/sdcard/qube-lab.xml",timeout=35)
    return list(ET.fromstring(adb("shell","cat","/sdcard/qube-lab.xml")).iter("node"))
def matches(n,key):
    return (n.get("resource-id","").endswith(":id/"+key[3:]) if key.startswith("id:") else
            n.get("class") == "android.widget.EditText" if key == "class:EditText" else
            key in (n.get("text"),n.get("content-desc")))
def welcome_dialog(visible):
    """Recognize the exact observed Qube welcome modal, not a clickable title."""
    titles=[n for n in visible if n.get("resource-id")==PKG+":id/alertTitle"
            and n.get("text") in ("QubeVM null","QubeVM 7.1.6")]
    messages=[n for n in visible if n.get("text","").startswith(
        "Welcome to Qube Emulator, a port of QEMU for Android devices.")]
    buttons=[n for n in visible if n.get("resource-id")=="android:id/button2"
             and n.get("text")=="OK" and n.get("enabled")=="true"]
    return len(titles)==len(messages)==len(buttons)==1

def dismiss_welcome():
    visible=nodes()
    if not welcome_dialog(visible):
        return False
    capture("welcome-observed")
    # Only uncheck a confirmed checked control, never toggle an unknown state.
    checks=[n for n in visible if n.get("text")=="Check for Updates on Startup"]
    if len(checks)==1 and checks[0].get("checked")=="true":
        tap("Check for Updates on Startup")
    # Revalidate identity on the latest snapshot before pressing OK.
    if not welcome_dialog(nodes()):
        raise RuntimeError("Welcome dialog changed before confirmation")
    tap("id:button2")
    record("QUBE_WELCOME_DISMISSED")
    capture("welcome-dismissed")
    return True

def find(key,seconds=35,optional=False,scroll=False):
    end=time.monotonic()+seconds
    while time.monotonic()<end:
        try:
            found=[n for n in nodes() if matches(n,key) and n.get("enabled")=="true"]
            if len(found)==1:
                b=list(map(int,re.findall(r"\d+",found[0].get("bounds",""))))
                if len(b)==4 and b[2]>b[0] and b[3]>b[1]:
                    return found[0],b
            if scroll:
                w,h=map(int,re.findall(r"(\d+)x(\d+)",adb("shell","wm","size"))[-1])
                adb("shell","input","swipe",str(w//2),str(int(h*.78)),str(w//2),str(int(h*.35)),"400")
        except (subprocess.SubprocessError,ET.ParseError):
            pass
        time.sleep(2)
    if optional: return None
    raise RuntimeError("Required unique UI control not found: "+key)
def tap(key,**kw):
    found=find(key,**kw)
    if not found:return False
    _,(x1,y1,x2,y2)=found
    adb("shell","input","tap",str((x1+x2)//2),str((y1+y2)//2))
    time.sleep(2)
    record("UI_TAP "+key)
    return True
def check_device():
    ds=[l.split() for l in adb("devices").splitlines()[1:] if l.strip()]
    assert len(ds)==1 and re.fullmatch(r"emulator-\d+",ds[0][0]) and ds[0][1:]==["device"]
    assert adb("shell","getprop","ro.kernel.qemu")=="1"
    assert adb("shell","getprop","ro.product.cpu.abi")=="x86_64"
    assert adb("shell","getenforce")=="Enforcing"
def main():
    check_device()
    assert not adb("shell","pm","list","packages",PKG)
    record("DISPOSABLE_EMULATOR_VERIFIED")
    apk,iso=map(pathlib.Path,sys.argv[1:3])
    adb("install",str(apk),timeout=240)
    record("QUBE_APK_INSTALLED")
    remote="/sdcard/Download/"+ISO
    adb("shell","mkdir","-p","/sdcard/Download")
    adb("push",str(iso),remote,timeout=600)
    assert adb("shell","sha256sum",remote,timeout=180).split()[0]==SHA
    record("FULL_ANDROID13_ISO_STAGED_VERIFIED")
    adb("shell","am","start","-n",PKG+"/com.qubevm.main.QubeEmuActivity")
    time.sleep(5)
    capture("qube-launch")
    # Official permission dialog only, on a disposable account-free emulator.
    # Android uses a typographic apostrophe in "Don’t allow"; use its
    # stable permission-controller resource ID instead of localized text.
    tap("id:permission_allow_button",seconds=15,optional=True)
    if find("id:permission_message",seconds=4,optional=True):
        raise RuntimeError("Host permission dialog still open")
    # Handle the observed first-run dialogs in any order, without downloading
    # updates or bypassing Android's consent UI. The compiled build may show
    # a same-version update prompt before or after firmware initialization.
    deadline=time.monotonic()+240
    while time.monotonic()<deadline:
        if find("New Version: 7.1.6",seconds=3,optional=True):
            tap("Do not Show Again")
            record("PINNED_VERSION_PROMPT_DISMISSED")
            continue
        try:
            if dismiss_welcome():
                continue
        except (subprocess.SubprocessError,ET.ParseError) as exc:
            report["last_ui_read_error"]=str(exc)[:300]
            time.sleep(2)
            continue
        if find("Write Access",seconds=3,optional=True):
            tap("Allow")
            if not find("QubeVM",seconds=12,optional=True):
                raise RuntimeError("QubeVM storage permission page not identified")
            for label in ("Allow access to manage all files","Allow access to all files","id:switch_widget"):
                control=find(label,seconds=4,optional=True)
                if control:
                    if control[0].get("checked")!="true":
                        tap(label)
                    adb("shell","input","keyevent","4")
                    time.sleep(2)
                    break
            else:raise RuntimeError("Storage consent control not found")
            continue
        if find("id:machineval",seconds=5,optional=True):
            break
        time.sleep(2)
    else:raise RuntimeError("First-launch UI never became ready; inspect last-state and UI labels")
    capture("after-permissions")
    find("id:machineval",seconds=60)
    # The compiled frontend exposes its fixed preset via the normal menu.
    if not tap("PREPARE ANDROID 13 LAB",seconds=5,optional=True):
        if not tap("Prepare Android 13 LAB",seconds=5,optional=True):
            tap("More options")
            tap("Prepare Android 13 LAB")
    find("Prepare complete Android 13")
    tap("OK")
    # Wait for the actual native-file hash and database readback to finish.
    deadline=time.monotonic()+240
    while time.monotonic()<deadline:
        if find("Android LAB preparation failed",seconds=3,optional=True):
            raise RuntimeError("Compiled preset rejected preparation; inspect saved UI")
        if find("Android LAB ready",seconds=5,optional=True):
            break
    else:raise RuntimeError("Preset did not report persisted verified settings")
    capture("preset-verified")
    record("COMPILED_PRESET_REPORTED_VERIFIED_PERSISTENCE")
    tap("OK")
    # Reselect the created machine through ordinary UI to load persisted config.
    tap("id:machineval",seconds=45)
    tap("DriveBridge Android 13 LAB",seconds=30)
    capture("configuration")
    tap("id:startvm",seconds=45)
    record("QUBE_GUEST_START_REQUESTED")
    # The previous run showed Android SystemUI immersive confirmation over every guest frame.
    # Dismiss only this exact informational dialog, not unknown consent screens.
    for _ in range(4):
        try:
            visible=nodes()
            if any(n.get("text")=="Viewing full screen" for n in visible):
                if not tap("Got it",seconds=8,optional=True):
                    raise RuntimeError("Immersive confirmation present but button not identified")
                record("HOST_IMMERSIVE_CONFIRMATION_DISMISSED")
                capture("guest-unobstructed")
                break
        except (subprocess.SubprocessError,ET.ParseError):
            pass
        time.sleep(3)
    for i in range(14):
        time.sleep(45)
        capture("guest-%02d"%i)
        if i in (0,3,13):
            try:
                (OUT/("guest-%02d-ui.txt"%i)).write_text("\n".join(sorted({n.get("text","")[:160]+" "+n.get("resource-id","") for n in nodes() if n.get("text") or n.get("resource-id")}))+"\n")
            except (subprocess.SubprocessError,ET.ParseError):
                pass
        print("GUEST_FRAME_CAPTURED_FOR_REVIEW",i,flush=True)
    # Never claim boot based on a screen capture alone or a host package launch.
    report["outcome"]="VISUAL_EVIDENCE_REQUIRES_REVIEW"
    record("BOOT_REQUIRES_INDEPENDENT_VISUAL_REVIEW")
    # The run captures observations, not a passing boot certification.
try:
    main()
except Exception as e:
    report["error"]=str(e)[:500]
    if "DISPOSABLE_EMULATOR_VERIFIED" in report["steps"]:
        capture("last-state")
        try:
            (OUT/"ui-labels.txt").write_text("\n".join(sorted({n.get("text","")[:160]+" "+n.get("resource-id","") for n in nodes() if n.get("text") or n.get("resource-id")}))+"\n")
        except Exception:pass
    record("STOPPED_WITHOUT_VERIFIED_GUEST_BOOT")
    sys.exit(1)
