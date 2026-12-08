#!/usr/bin/env python3
"""Passive debug TCP peer: observe real service/session telemetry without sending protocol or authentication data."""
import json
import re
import socket
import subprocess
import time
from pathlib import Path

OUT=Path("transport-evidence")
PKG="com.headswap.desk"
SERVICE=PKG+"/.BridgeService"
PORT=7240
PAT=re.compile(r"\bDB (SESSION|RESOURCE|VIDEO|AUDIO|APP) v1 scope=([a-z_]+)\b(?: [A-Za-z0-9_]+=[A-Za-z0-9_.+\-]+)*$")

def adb(*args, check=True):
    p=subprocess.run(["adb",*args],capture_output=True,text=True,timeout=40)
    if check and p.returncode:
        raise RuntimeError("ADB command failed: "+args[0])
    return p

def markers():
    p=adb("logcat","-d","-s","HeadSwapDesk:I")
    result=[]
    for line in p.stdout.splitlines():
        m=PAT.search(line)
        if m:
            result.append(m.group(0))
    return result

def wait_for(pred,seconds):
    until=time.monotonic()+seconds
    while time.monotonic()<until:
        lines=markers()
        if pred(lines):
            return lines
        time.sleep(.5)
    raise RuntimeError("Required diagnostic marker not observed")

def main():
    OUT.mkdir(exist_ok=True)
    report={"scope":"passive debug TCP peer on disposable API36 AVD; no HU messages, auth, USB, video or audio playback proof",
            "api":None,"socketAccepted":False,"peerBytesReceived":0,"sessionAssigned":False,
            "resourceSamples":0,"terminalObserved":False,"status":"FAILED"}
    try:
        report["api"]=int(adb("shell","getprop","ro.build.version.sdk").stdout.strip())
        assert report["api"]==36
        # Restrict this lab probe to the disposable AVD owner user.
        report["androidUser"]=int(adb("shell","am","get-current-user").stdout.strip())
        assert report["androidUser"]==0, "Expected disposable owner user"
        adb("install","android/app/build/outputs/apk/debug/app-debug.apk")
        adb("shell","input","keyevent","KEYCODE_WAKEUP")
        adb("shell","wm","dismiss-keyguard")
        # Launch normally, then invoke the existing non-exported debug service as
        # its own UID on a disposable debuggable APK. Use the explicit owner user;
        # am defaults to USER_CURRENT (-2), denied for the app UID.
        # No manifest or permission changes.
        activity=adb("shell","cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",PKG).stdout.strip().splitlines()[-1]
        assert activity.startswith(PKG+"/")
        adb("shell","am","start","-W","-n",activity)
        time.sleep(2)
        adb("logcat","-c")
        with socket.socket() as server:
            server.bind(("127.0.0.1",PORT))
            server.listen(1)
            server.settimeout(20)
            adb("reverse","tcp:"+str(PORT),"tcp:"+str(PORT))
            p=adb("shell","run-as",PKG,"am","start-foreground-service","--user","0","-n",SERVICE,"--ei","debug_tcp",str(PORT),check=False)
            report["startCommandExit"]=p.returncode
            report["startCommandOutput"]=(p.stdout+p.stderr)[:1000]
            assert p.returncode==0 and not re.search(r"error|exception|denial|not allowed",p.stdout+p.stderr,re.I),"Service start refused"
            with server.accept()[0] as peer:
                report["socketAccepted"]=True
                peer.settimeout(.5)
                until=time.monotonic()+23
                while time.monotonic()<until:
                    try:
                        data=peer.recv(16384)
                        if not data:
                            report["peerClosedEarly"]=True
                            break
                        report["peerBytesReceived"]+=len(data)
                    except socket.timeout:
                        pass
                lines=markers()
                report["sessionAssigned"]=any("scope=service_session_assignment" in l and "transport=TCP_DEBUG" in l for l in lines)
                report["resourceSamples"]=sum("scope=host_process" in l and re.search(r"\bpssKiB=\d+\b",l) is not None for l in lines)
                assert report["sessionAssigned"],"Real service assignment absent"
                assert not report.get("peerClosedEarly"),"Peer closed before observation window"
                assert report["resourceSamples"]>=2,"Insufficient real process resource samples"
            lines=wait_for(lambda ls:any("scope=local_session_milestones" in l and "terminal=true" in l and "TRANSPORT_START_INVOKEDCount=1" in l for l in ls),12)
            report["terminalObserved"]=True
            # Two empty passive sessions are not a handshake. Require no accepted protocol or video write.
            terminal=[l for l in lines if "scope=local_session_milestones" in l and "terminal=true" in l][-1]
            assert "PROTOCOL_ACCEPTEDCount=0" in terminal and "FIRST_NONEMPTY_VIDEO_DATA_WRITECount=0" in terminal
            report["status"]="PASS_PASSIVE_SESSION_ONLY"
    except Exception as exc:
        report["error"]=type(exc).__name__+": "+str(exc)
    finally:
        try:
            (OUT/"typed-markers.txt").write_text("\n".join(markers())+"\n")
        except Exception:
            pass
        adb("reverse","--remove","tcp:"+str(PORT),check=False)
        adb("shell","am","force-stop",PKG,check=False)
        (OUT/"result.json").write_text(json.dumps(report,indent=2)+"\n")
        print(json.dumps(report))
    return 0 if report["status"]=="PASS_PASSIVE_SESSION_ONLY" else 1

if __name__=="__main__":
    raise SystemExit(main())
