#!/usr/bin/env python3
"""QubeVM public-UI boot attempt on a fresh disposable Android x86_64 emulator."""
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.qubevm.main"
ISO = "Bliss-v16.9.7-x86_64-OFFICIAL-foss-20240911.iso"
SHA = "0f38520bd2bd43e1426a03ee5a8235bbddafb77ec9e6ff6b2670234e23360adc"
OUT = pathlib.Path("qube-evidence")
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
    # All-files access is upstream's documented requirement for this
    # account-free disposable lab only. Use Android's visible consent UI.
    # Actual first-run screenshot and UI dump showed a second modal.
    if find("QubeVM 7.1.6",seconds=15,optional=True):
        if find("Check for Updates on Startup",seconds=4,optional=True):
            tap("Check for Updates on Startup")
        tap("OK")
        record("QUBE_WELCOME_DISMISSED")
        capture("welcome-dismissed")
    if find("Write Access",seconds=90,optional=True):
        tap("Allow")
        # Verify settings page belongs to QubeVM before touching any switch.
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
    capture("after-permissions")
    tap("id:machineval",seconds=60)
    tap("New")
    tap("class:EditText")
    adb("shell","input","text","DriveBridge-LAB")
    tap("Create")
    tap("id:cpusectionheaderl",scroll=True)
    tap("id:architectureval",scroll=True)
    tap("x86_64")
    # The upstream RAM slider uses 64, 128, then 256 MB steps. Set using
    # the visible slider and verify the displayed allocation before boot.
    node,(x1,y1,x2,y2)=find("id:rammemval",scroll=True)
    adb("shell","input","tap",str(x1+20),str((y1+y2)//2))
    for _ in range(20):
        n,_=find("id:rammemValueDisplay",seconds=10)
        value=int(re.search(r"\d+",n.get("text","")).group())
        if value==2048:break
        adb("shell","input","keyevent","22" if value<2048 else "21")
    n,_=find("id:rammemValueDisplay",seconds=10)
    assert n.get("text")=="2048M", "Exact 2048 MB guest allocation not confirmed"
    record("GUEST_RAM_2048_MB_CONFIRMED")
    # Use standard software emulation, no privileged KVM or device changes.
    kvm=find("id:enablekvmval",seconds=8,optional=True)
    if kvm and kvm[0].get("checked")=="true":
        tap("id:enablekvmval")
    tap("id:removablestorageheaderl",scroll=True)
    tap("id:cdromimgcheck",scroll=True)
    tap("id:cdromimgval")
    # Only public file picker options; stop safely if labels differ.
    if not tap("Open",seconds=8,optional=True):tap("Browse")
    if not tap(ISO,seconds=10,optional=True):
        tap("Show roots",seconds=10,optional=True)
        tap("Downloads")
        tap(ISO)
    capture("media-selected")
    record("GUEST_CDROM_SELECTED")
    tap("id:networkheaderl",scroll=True)
    tap("id:netcfgval")
    tap("None")
    record("GUEST_NETWORK_DISABLED")
    tap("id:bootheaderl",scroll=True)
    tap("id:bootfromval")
    tap("CDROM")
    capture("configuration")
    # Start button may be above the current viewport; return to top.
    for _ in range(8):
        if tap("id:startvm",seconds=5,optional=True):break
        w,h=map(int,re.findall(r"(\d+)x(\d+)",adb("shell","wm","size"))[-1])
        adb("shell","input","swipe",str(w//2),str(int(h*.25)),str(w//2),str(int(h*.8)),"350")
    else:raise RuntimeError("Start control not found")
    record("QUBE_GUEST_START_REQUESTED")
    for i in range(8):
        time.sleep(45)
        capture("guest-%02d"%i)
        print("GUEST_FRAME_CAPTURED_FOR_REVIEW",i,flush=True)
    # Never claim boot based on a screen capture alone or a host package launch.
    report["outcome"]="VISUAL_EVIDENCE_REQUIRES_REVIEW"
    record("BOOT_REQUIRES_INDEPENDENT_VISUAL_REVIEW")
    raise RuntimeError("Guest boot not machine-verified; inspect actual screenshots")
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
