#!/usr/bin/env python3
"""Fail closed on side-by-side LAB package identity and component exposure."""
import json
import pathlib
import sys
import xml.etree.ElementTree as ET

A="{http://schemas.android.com/apk/res/android}"
PACKAGE="com.headswap.desk.vmlab"
NS="com.headswap.desk"
def require(ok,reason):
    if not ok: raise RuntimeError(reason)
def verify(root):
    require(root.get("package")==PACKAGE,"Wrong package identity")
    app=root.find("application")
    require(app is not None,"No application")
    require(app.get(A+"debuggable")=="true","Expected debug-only package")
    require(app.get(A+"allowBackup")=="false","LAB backup must be disabled")
    def qualified(name):
        return PACKAGE+name if name.startswith(".") else name
    components={}
    for node in app:
        if node.tag in ("activity","activity-alias","service","provider","receiver"):
            name=qualified(node.get(A+"name",""))
            require(name and name not in components,"Duplicate or unnamed component")
            components[name]=node
    disabled=[
        NS+".dex.DexSetupActivity",NS+".BridgeService",
        NS+".desktop.AndroidDesktopActivity",NS+".desktop.DriveDeckFullscreenActivity",
        NS+".dex.VdmHostProvider","rikka.shizuku.ShizukuProvider",
        NS+".cluster.ClusterNavigationListener",NS+".embed.EmbeddedDisplayService",
        NS+".dex.DelegatedDesktopService",NS+".dex.PhonePairingService",
        NS+".ui.StopReceiver",NS+".link.car.CarAclReceiver",
    ]
    for name in disabled:
        require(name in components and components[name].get(A+"enabled")=="false",
                "Ordinary host endpoint active or missing: "+name)
    worker=components.get(NS+".virtualguest.GuestProcessLabService")
    require(worker is not None and worker.get(A+"exported")=="false" and
            worker.get(A+"process")==":guest_vm_lab","VM worker is not private and separate")
    preview=components.get(NS+".virtualguest.GuestPhoneLabActivity")
    require(preview is not None and preview.get(A+"exported")=="false","Preview is externally accessible")
    launchers=[]
    for name,node in components.items():
        if node.get(A+"enabled")=="false":continue
        for filt in node.findall("intent-filter"):
            actions={n.get(A+"name") for n in filt.findall("action")}
            categories={n.get(A+"name") for n in filt.findall("category")}
            require("android.hardware.usb.action.USB_ACCESSORY_ATTACHED" not in actions,
                    "Enabled USB car receiver: "+name)
            if "android.intent.action.MAIN" in actions and "android.intent.category.LAUNCHER" in categories:
                launchers.append(name)
    require(launchers==[NS+".virtualguest.GuestArm64ImportActivity"],
            "Unexpected enabled launchers: "+str(launchers))
    return {"package":PACKAGE,"disabled_host_endpoints":len(disabled),
            "private_worker":True,"private_preview":True,"active_launcher":launchers[0],
            "usb_car_entry_disabled":True,"scope":"manifest configuration only; runtime isolation untested"}

if __name__=="__main__":
    require(len(sys.argv)==3,"Usage: verify-phone-lab-manifest.py manifest.xml report.json")
    report=verify(ET.parse(sys.argv[1]).getroot())
    pathlib.Path(sys.argv[2]).write_text(json.dumps(report,indent=2)+"\n")
    print("PHONE_LAB_MANIFEST_ISOLATION_VERIFIED",report["disabled_host_endpoints"])
