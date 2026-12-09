#!/usr/bin/env python3
"""Exercise compiled ARM64 guest preset on isolated Android x86 host."""
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG = "com.qubevm.main.lab"
DISKS = (
    ("vda.qcow2", 2230714368, "f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef"),
    ("vdb.qcow2", 196864, "de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745"),
)
OUT = pathlib.Path("qube-arm64-android-host-evidence")
OUT.mkdir(exist_ok=True)
report = {"steps": [], "boot_verified": False, "scope": "ARM64 guest inside Android x86_64 SDK host; no accounts; no root; no physical phone proof"}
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
    apk,media=map(pathlib.Path,sys.argv[1:3])
    adb("install",str(apk),timeout=240)
    record("QUBE_APK_INSTALLED")
    adb("install","android/app/build/outputs/apk/debug/app-debug.apk",timeout=240)
    adb("install","android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk",timeout=240)
    record("DRIVEBRIDGE_LIVE_CONSUMER_INSTALLED")
    # Explicit CI-only consent marker in the disposable debug app's private files.
    adb("shell","run-as",PKG,"mkdir","-p","files")
    adb("shell","run-as",PKG,"touch","files/enable-ci-guest-frame-evidence")
    record("CI_NATIVE_FRAME_EVIDENCE_ENABLED")
    remote="/sdcard/Download/DriveBridge-Android17-ARM64"
    adb("shell","mkdir","-p",remote)
    for name,size,sha in DISKS:
        local=media/name
        assert local.stat().st_size==size
        with local.open("rb") as stream:
            assert hashlib.file_digest(stream,"sha256").hexdigest()==sha
        adb("push",str(local),remote+"/"+name,timeout=600)
        assert adb("shell","sha256sum",remote+"/"+name,timeout=180).split()[0]==sha
        record("VERIFIED_ARM64_DISK_STAGED "+name)
    record("FULL_ANDROID17_ARM64_DISKS_STAGED_VERIFIED")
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
        if (find("QubeVM 7.1.6",seconds=3,optional=True) or
            (find("QubeVM null",seconds=3,optional=True) and
             any(n.get("text","").startswith("Welcome to Qube Emulator, a port of QEMU for Android devices.") for n in nodes()))):
            if find("Check for Updates on Startup",seconds=3,optional=True):
                tap("Check for Updates on Startup")
            tap("OK")
            record("QUBE_WELCOME_DISMISSED")
            capture("welcome-dismissed")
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
    else:raise RuntimeError("First-launch UI never became ready")
    capture("after-permissions")
    find("id:machineval",seconds=60)
    # The compiled frontend exposes its fixed preset via the normal menu.
    if not tap("PREPARE ANDROID 17 ARM64 LAB",seconds=5,optional=True):
        if not tap("Prepare Android 17 ARM64 LAB",seconds=5,optional=True):
            tap("More options")
            tap("Prepare Android 17 ARM64 LAB")
    find("Prepare Android 17 ARM64")
    tap("OK")
    # Wait for the actual native-file hash and database readback to finish.
    deadline=time.monotonic()+420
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
    tap("DriveBridge Android 17 ARM64 LAB",seconds=30)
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
    # Preserve only the named guest UART, not the host's general private files.
    # The APK is debug-only and the host is an authorized disposable emulator.
    report["resource_profile"] = "nested-diagnostic-4096MiB-4vCPU"
    report["guest_serial_samples"] = []
    report["frame_hashes"] = []
    started=time.monotonic()
    for i in range(60):
        time.sleep(30)
        capture("guest-%02d"%i)
        png=OUT/("guest-%02d.png"%i)
        if png.is_file():
            report["frame_hashes"].append({"frame":i,"sha256":hashlib.sha256(png.read_bytes()).hexdigest(),
                                           "elapsed_seconds":round(time.monotonic()-started,2)})
        if i in (0,5,10,20,30,40,50,59):
            entry={"frame":i}
            try:
                directory="files/drivebridge-arm64-guest"
                files=adb("shell","run-as",PKG,"ls",directory,timeout=10).splitlines()
                matches=[x for x in files if re.fullmatch(r"guest-uart-\d+\.log",x)]
                if len(matches)!=1:
                    raise RuntimeError("Expected exactly one guest UART; found "+str(len(matches)))
                data=subprocess.run(["adb","exec-out","run-as",PKG,"tail","-c","524288",directory+"/"+matches[0]],
                                    check=True,capture_output=True,timeout=20).stdout
                name="guest-uart-%02d.log"%i
                (OUT/name).write_bytes(data)
                entry.update(file=name,bytes=len(data))
                # Host app memory only; no general device app inventory.
                memory=adb("shell","dumpsys","meminfo",PKG,timeout=20)
                summary=[line.strip() for line in memory.splitlines() if "TOTAL PSS:" in line or "TOTAL RSS:" in line]
                entry["host_app_memory"]=summary
                print("GUEST_UART_SAMPLE",i,len(data),flush=True)
            except (RuntimeError,subprocess.SubprocessError) as e:
                entry["error"]=str(e)[:300]
                print("GUEST_UART_UNAVAILABLE",i,flush=True)
            report["guest_serial_samples"].append(entry)
            (OUT/"report.json").write_text(json.dumps(report,indent=2)+"\n")
        if i in (0,3,15,30,59):
            try:
                (OUT/("guest-%02d-ui.txt"%i)).write_text("\n".join(sorted({n.get("text","")[:160]+" "+n.get("resource-id","") for n in nodes() if n.get("text") or n.get("resource-id")}))+"\n")
            except (subprocess.SubprocessError,ET.ParseError):
                pass
        print("GUEST_FRAME_CAPTURED_FOR_REVIEW",i,flush=True)
        if i==1:
            live=subprocess.run(["adb","shell","am","instrument","-w","-r","-e","probe","guest-qge-live",
                                 "com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe"],
                                capture_output=True,text=True,timeout=100)
            (OUT/"live-instrumentation.txt").write_text(live.stdout+live.stderr)
            print(live.stdout,flush=True)
            report["live_binder_verified"]=False
            if live.returncode==0 and "QGE_LIVE_CARLIFE_ENCODED_REQUIRES_DECODE" in live.stdout and "INSTRUMENTATION_CODE: -1" in live.stdout:
                match=re.search(r"INSTRUMENTATION_RESULT: liveSources=(\d+)",live.stdout)
                if not match or not 1<=int(match[1])<=3:raise RuntimeError("Invalid live source count")
                for name in ["qge-live.h264"]+[f"qge-live-source-{n}.png" for n in range(int(match[1]))]:
                    data=subprocess.run(["adb","exec-out","run-as","com.headswap.desk","cat","files/"+name],
                                        check=True,capture_output=True,timeout=20).stdout
                    if not 0<len(data)<=20*1024*1024:raise RuntimeError("Invalid live evidence size")
                    (OUT/name).write_bytes(data)
                check=subprocess.run([sys.executable,str(pathlib.Path(__file__).with_name("verify-live-qge.py")),str(OUT)],
                                     capture_output=True,text=True,timeout=60)
                (OUT/"live-decode-log.txt").write_text(check.stdout+check.stderr)
                print(check.stdout,flush=True)
                report["live_binder_verified"]=check.returncode==0
            record("LIVE_QGE_BINDER_ATTEMPT_RECORDED")

    # Never claim boot based on a screen capture alone or a host package launch.
    # Read only the allowlisted private QGE PNGs; not Android screenshots.
    report["native_guest_frames"]=[]
    try:
        names=adb("shell","run-as",PKG,"ls","files/ci-guest-frame-evidence",timeout=15).splitlines()
        import struct
        for name in sorted(names):
            if not re.fullmatch(r"frame-[0-7]-gen--?\d+\.png",name):
                continue
            data=subprocess.run(["adb","exec-out","run-as",PKG,"cat","files/ci-guest-frame-evidence/"+name],
                                check=True,capture_output=True,timeout=20).stdout
            if not (24<=len(data)<=20*1024*1024 and data.startswith(b"\x89PNG\r\n\x1a\n") and data[12:16]==b"IHDR"):
                raise RuntimeError("Invalid native guest PNG")
            width,height=struct.unpack(">II",data[16:24])
            if not 1<=width<=2048 or not 1<=height<=2048:raise RuntimeError("Invalid native guest dimensions")
            (OUT/("native-"+name)).write_bytes(data)
            report["native_guest_frames"].append({"file":"native-"+name,"width":width,"height":height,
                                                   "sha256":hashlib.sha256(data).hexdigest()})
        print("NATIVE_QGE_FRAME_EVIDENCE_COUNT",len(report["native_guest_frames"]),flush=True)
    except (RuntimeError,subprocess.SubprocessError) as exc:
        report["native_frame_evidence_error"]=str(exc)[:300]
    finally:
        adb("shell","run-as",PKG,"rm","-f","files/enable-ci-guest-frame-evidence",timeout=10)
    report["distinct_screenshot_hashes"]=len({f["sha256"] for f in report["frame_hashes"]})
    report["outcome"]="VISUAL_AND_UART_EVIDENCE_REQUIRES_REVIEW"
    record("BOOT_REQUIRES_INDEPENDENT_VISUAL_REVIEW")
    # The run captures observations, not a passing boot certification.
    if not report.get("live_binder_verified"):raise RuntimeError("Live QGE Binder content not independently verified")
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
