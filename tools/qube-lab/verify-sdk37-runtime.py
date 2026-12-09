#!/usr/bin/env python3
"""Direct Android SDK API 37 emulator app baseline; NOT a nested phone guest."""
import hashlib
import json
import pathlib
import re
import runpy
import subprocess
import sys
import time

g=runpy.run_path(str(pathlib.Path(__file__).with_name("verify-guest-runtime.py")))
require,run,read_guest,component_from,foreground_activity=(g[k] for k in
    ("require","run","read_guest","component_from","foreground_activity"))
apk_dir=pathlib.Path(sys.argv[1])
signer=sys.argv[2]
out=pathlib.Path("sdk37-evidence")
out.mkdir(exist_ok=True)
report={"scope":"Direct SDK emulator x86_64 only, not nested Android or phone-host integration",
        "boot_verified":False,"desktop_verified":False,"apps_verified":False,"apps":[]}
def save():
    (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
save()
try:
    devices=[x.split() for x in run("adb","devices").splitlines()[1:] if x.strip()]
    require(len(devices)==1 and re.fullmatch(r"emulator-\d+",devices[0][0]) and devices[0][1:]==["device"],
            "Exactly one disposable Android emulator is required")
    serial=devices[0][0]
    def adb(*cmd,**kw):return run("adb","-s",serial,*cmd,**kw)
    def shell(*cmd):return adb("shell",*cmd)
    def capture(name):
        png=adb("exec-out","screencap","-p",binary=True)
        require(png.startswith(b"\x89PNG\r\n\x1a\n"),"Screenshot unavailable")
        (out/(name+".png")).write_bytes(png)
    observed=read_guest(shell)
    report["guest"]=observed
    report["kernel_qemu"]=shell("getprop","ro.kernel.qemu")
    report["selinux"]=observed["selinux"]
    save()
    require(report["kernel_qemu"]=="1" and report["selinux"]=="Enforcing","Not an enforcing SDK emulator")
    require(observed["abi"]=="x86_64" and observed["sdk"]=="37" and observed["release"]=="17","Not Android 17 API 37 x86_64")
    require(observed["boot"]=="1","System boot incomplete")
    report["boot_verified"]=True
    capture("initial-system")
    save()
    require(observed["provisioned"]=="1" and observed["setup"]=="1","Initial setup incomplete; no automatic bypass")
    home=component_from(shell("cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.HOME"))
    shell("input","keyevent","KEYCODE_HOME")
    time.sleep(3)
    require(foreground_activity(shell("dumpsys","activity","activities"),home.split("/")[0],home),
            "Resolved home is not the focused activity")
    capture("desktop")
    report["desktop_verified"]=True
    save()
    inputs=[]
    for pkg,expected,name in g["APKS"]:
        apk=apk_dir/name
        with apk.open("rb") as f:actual=hashlib.file_digest(f,"sha256").hexdigest()
        require(actual==expected,"APK digest mismatch: "+name)
        (out/(name+".signature.txt")).write_text(run(signer,"verify","--verbose","--print-certs",str(apk))+"\n")
        require("package:"+pkg not in shell("pm","list","packages",pkg).splitlines(),"Expected clean emulator")
        inputs.append((pkg,apk,actual))
    for pkg,apk,digest in inputs:
        item={"package":pkg,"sha256":digest,"installed":False,"foreground_verified":False}
        report["apps"].append(item)
        try:
            result=adb("install",str(apk),timeout=240).splitlines()
            require(result and result[-1]=="Success","Install failed")
            require(shell("pm","path",pkg).startswith("package:"),"Package not installed")
            item["installed"]=True
            component=component_from(shell("cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",pkg),pkg)
            started=shell("am","start","-W","-n",component)
            (out/(pkg+"-start.txt")).write_text(started+"\n")
            require(re.search(r"^Status:\s+ok\s*$",started,re.M),"Activity start failed")
            for _ in range(12):
                activity=foreground_activity(shell("dumpsys","activity","activities"),pkg)
                if activity:
                    item["foreground_activity"]=activity
                    item["foreground_verified"]=True
                    break
                time.sleep(2)
            capture(pkg)
            require(item["foreground_verified"],"App did not become foreground")
        except Exception as exc:
            item["error"]=str(exc)[:500]
            try:capture(pkg+"-blocked")
            except Exception:pass
        save()
    report["apps_verified"]=len(report["apps"])==2 and all(a["foreground_verified"] for a in report["apps"])
    require(report["apps_verified"],"Not all app foreground gates passed")
    report["outcome"]="DIRECT_SDK37_DESKTOP_AND_APPS_VERIFIED"
    print(report["outcome"],flush=True)
except Exception as exc:
    report["error"]=str(exc)[:500]
    raise
finally:
    save()
