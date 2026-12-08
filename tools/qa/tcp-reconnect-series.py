#!/usr/bin/env python3
"""Fifty subsequent local pre-auth TCP reconnects; not USB recovery or restored app/video state."""
import importlib.util
import json
import math
import statistics
import re
import socket
import time
from pathlib import Path

spec=importlib.util.spec_from_file_location("greeting_fixture",Path(__file__).with_name("protocol-greeting.py"))
g=importlib.util.module_from_spec(spec)
spec.loader.exec_module(g)
OUT=Path("transport-evidence")
N=51

def count_markers(lines,scope,terminal=False):
    return [l for l in lines if "scope="+scope+" " in l and (not terminal or "terminal=true" in l)]

def fields(line):
    return dict(re.findall(r"\b([A-Za-z0-9_]+)=([A-Za-z0-9_.+\-]+)",line))

def main():
    OUT.mkdir(exist_ok=True)
    report={"schema":1,"scope":"Local API36 debug TCP pre-auth peer close and explicit new service start, same process; not USB reconnect, automatic recovery, restored application state or HSD benchmark",
            "plannedSessions":N,"cycles":[],"status":"FAILED"}
    try:
        assert g.adb("shell","getprop","ro.build.version.sdk").stdout.strip()=="36"
        assert g.adb("shell","am","get-current-user").stdout.strip()=="0"
        g.adb("install","android/app/build/outputs/apk/debug/app-debug.apk")
        g.adb("shell","input","keyevent","KEYCODE_WAKEUP")
        g.adb("shell","wm","dismiss-keyguard")
        activity=g.adb("shell","cmd","package","resolve-activity","--brief","-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER",g.PKG).stdout.strip().splitlines()[-1]
        assert activity.startswith(g.PKG+"/")
        g.adb("shell","am","start","-W","-n",activity)
        time.sleep(2)
        pid=g.adb("shell","pidof",g.PKG).stdout.strip()
        assert re.fullmatch(r"[1-9][0-9]*",pid)
        g.adb("logcat","-c")
        with socket.socket() as server:
            server.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
            server.bind(("127.0.0.1",g.PORT))
            server.listen(1)
            server.settimeout(20)
            g.adb("reverse","tcp:"+str(g.PORT),"tcp:"+str(g.PORT))
            for i in range(1,N+1):
                row={"session":i,"status":"FAILED"}
                report["cycles"].append(row)
                start=time.monotonic_ns()
                p=g.adb("shell","run-as",g.PKG,"am","start-foreground-service","--user","0","-n",g.SERVICE,"--ei","debug_tcp",str(g.PORT),check=False)
                assert p.returncode==0 and not re.search(r"error|exception|denial|not allowed",p.stdout+p.stderr,re.I),"Service start refused"
                with server.accept()[0] as peer:
                    row["startToAcceptMs"]=(time.monotonic_ns()-start)/1e6
                    peer.settimeout(5)
                    begin=time.monotonic_ns()
                    peer.sendall(g.greeting(bytes([8,2,16,0])))
                    row["replyTypes"]=g.receive_greeting(peer)
                    row["greetingRoundTripMs"]=(time.monotonic_ns()-begin)/1e6
                    lines=g.wait_for(lambda ls:len(count_markers(ls,"service_session_assignment"))>=i,8)
                    assignments=count_markers(lines,"service_session_assignment")
                    assert len(assignments)==i,"Unexpected extra session"
                    assignment=fields(assignments[-1])
                    assert assignment["transport"]=="TCP_DEBUG"
                    row["assignment"]=assignment
                end=time.monotonic_ns()
                lines=g.wait_for(lambda ls:len(count_markers(ls,"local_session_milestones",True))>=i,12)
                terminal=count_markers(lines,"local_session_milestones",True)
                assert len(terminal)==i
                f=fields(terminal[-1])
                for k,v in {"TRANSPORT_START_INVOKEDCount":"1","PROTOCOL_ACCEPTEDCount":"1","PROTOCOL_REPEATEDCount":"0","PROTOCOL_REJECTEDCount":"0","AUTH_RESULT_PARSEDCount":"0","AUTH_RESULT_UNPARSEDCount":"0","FIRST_NONEMPTY_VIDEO_DATA_WRITECount":"0","invalidClockSamples":"0"}.items():
                    assert f.get(k)==v,"Unexpected terminal counter "+k
                row["terminal"]=f
                row["closeToTerminalObservationMs"]=(time.monotonic_ns()-end)/1e6
                # Allow main-thread service cleanup. No app restart or forced stop between cycles.
                time.sleep(1)
                assert g.adb("shell","pidof",g.PKG).stdout.strip()==pid,"Host process changed"
                row["status"]="PASS"
                print(json.dumps(row))
        assert len(count_markers(g.markers(),"local_session_milestones",True))==N
        report["metrics"]={}
        for metric in ("startToAcceptMs","greetingRoundTripMs","closeToTerminalObservationMs"):
            values=sorted(row[metric] for row in report["cycles"])
            assert len(values)==N and all(math.isfinite(v) and v>=0 for v in values)
            report["metrics"][metric]={"n":N,"min":values[0],"median":statistics.median(values),"mean":statistics.mean(values),"max":values[-1],"p95":values[math.ceil(.95*N)-1]}
        report["status"]="PASS_LOCAL_PREAUTH_SESSIONS"
    except Exception as e:
        report["error"]=type(e).__name__+": "+str(e)
    finally:
        try:
            (OUT/"typed-markers.txt").write_text("\n".join(g.markers())+"\n")
        except Exception:
            pass
        g.adb("reverse","--remove","tcp:"+str(g.PORT),check=False)
        g.adb("shell","am","force-stop",g.PKG,check=False)
        report["completedSessions"]=sum(x["status"]=="PASS" for x in report["cycles"])
        report["completedReconnects"]=max(0,report["completedSessions"]-1)
        (OUT/"result.json").write_text(json.dumps(report,indent=2)+"\n")
        print(json.dumps(report))
    return 0 if report["status"]=="PASS_LOCAL_PREAUTH_SESSIONS" else 1

if __name__=="__main__":
    raise SystemExit(main())
