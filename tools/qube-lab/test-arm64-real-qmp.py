#!/usr/bin/env python3
"""Exercise the production LAB click helper against a real disposable QEMU.

No Android image, user data, network, or physical device is involved.
This verifies QMP routing and event acceptance, not Android input delivery.
"""
import ast
import json
import pathlib
import socket
import subprocess
import tempfile
import time

SOURCE=pathlib.Path(__file__).with_name("capture-android17-arm64.py")

def load_click(qmp):
    tree=ast.parse(SOURCE.read_text())
    nodes=[node for node in ast.walk(tree) if isinstance(node,ast.FunctionDef)
           and node.name=="guarded_absolute_click"]
    if len(nodes)!=1:
        raise RuntimeError("Expected unique production helper")
    namespace=dict(qmp=qmp,time=time,json=json)
    exec(compile(ast.fix_missing_locations(ast.Module(body=nodes,type_ignores=[])),
                 str(SOURCE),"exec"),namespace)
    return namespace["guarded_absolute_click"]

def require(condition,message):
    if not condition: raise RuntimeError(message)

def exercise(relative_mouse):
    with tempfile.TemporaryDirectory(prefix="db-qmp-") as tmp:
        sockpath=str(pathlib.Path(tmp)/"qmp.sock")
        cmd=["qemu-system-aarch64","-machine","virt","-cpu","cortex-a57",
             "-accel","tcg","-m","128","-nodefaults","-display","none",
             "-serial","none","-monitor","none","-nic","none",
             "-device","qemu-xhci,id=usb-bus",
             "-device","usb-tablet,bus=usb-bus.0",
             "-device","usb-kbd,bus=usb-bus.0",
             "-qmp",f"unix:{sockpath},server=on,wait=off"]
        if relative_mouse:
            cmd+=["-device","usb-mouse,bus=usb-bus.0"]
        with subprocess.Popen(cmd,stdout=subprocess.DEVNULL,stderr=subprocess.PIPE) as proc:
            try:
                deadline=time.monotonic()+15
                while not pathlib.Path(sockpath).exists():
                    require(proc.poll() is None,"QEMU exited before socket creation")
                    require(time.monotonic()<deadline,"QMP socket timeout")
                    time.sleep(.05)
                with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as conn:
                    conn.settimeout(10)
                    conn.connect(sockpath)
                    with conn.makefile("rwb") as stream:
                        require("QMP" in json.loads(stream.readline()),"Missing QMP greeting")
                        sequence=0
                        def qmp(command,arguments=None):
                            nonlocal sequence
                            sequence+=1
                            request={"execute":command,"id":sequence}
                            if arguments is not None:request["arguments"]=arguments
                            stream.write((json.dumps(request)+"\n").encode())
                            stream.flush()
                            while True:
                                line=stream.readline()
                                require(bool(line),"QMP disconnected")
                                response=json.loads(line)
                                if response.get("id")!=sequence:continue
                                if "error" in response:raise RuntimeError(str(response["error"]))
                                return response["return"]
                        qmp("qmp_capabilities")
                        version=qmp("query-version")
                        mice=qmp("query-mice")
                        if relative_mouse:
                            candidates=[m for m in mice if not m.get("absolute")]
                            require(len(candidates)==1,"Expected one relative mouse")
                            qmp("human-monitor-command",{"command-line":f"mouse_set {candidates[0]['index']}"})
                            mice=qmp("query-mice")
                            require(any(m.get("current") and not m.get("absolute") for m in mice),
                                    "Failed to reproduce relative mouse conflict")
                        else:
                            require(len(mice)==1 and mice[0].get("absolute") and mice[0].get("current"),
                                    "Tablet-only topology is not uniquely active")
                        evidence={}
                        load_click(qmp)(1130,687,1280,800,evidence)
                        require(evidence.get("qmp_acknowledged") is True,"No input acknowledgement")
                        require(evidence.get("selected_pointer",{}).get("absolute") is True,
                                "Absolute tablet not selected")
                        print(json.dumps({"relative_mouse":relative_mouse,"version":version,
                                          "before":mice,"evidence":evidence}),flush=True)
                        qmp("quit")
                        proc.wait(timeout=10)
                        require(proc.returncode==0,"QEMU did not exit cleanly")
            finally:
                if proc.poll() is None:
                    proc.terminate()
                    try:proc.wait(timeout=5)
                    except subprocess.TimeoutExpired:
                        proc.kill()
                        proc.wait(timeout=5)
                errors=proc.stderr.read().decode(errors="replace")
                if errors:print(errors[-4000:])

if __name__=="__main__":
    exercise(False)
    exercise(True)
    print("REAL_QEMU_QMP_ROUTING_VERIFIED; ANDROID_DELIVERY_NOT_TESTED")
