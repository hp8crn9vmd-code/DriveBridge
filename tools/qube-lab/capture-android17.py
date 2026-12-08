#!/usr/bin/env python3
"""Capture real guest display via QMP; no host files or network exposed to guest."""
import json
import os
import pathlib
import socket
import subprocess
import sys
import time

iso=pathlib.Path(sys.argv[1]).resolve()
out=pathlib.Path("android17-evidence").resolve()
out.mkdir(exist_ok=True)
work=pathlib.Path(os.environ["RUNNER_TEMP"])/"android17-vm"
work.mkdir(exist_ok=True)
sock=work/"qmp.sock"
if sock.exists(): raise RuntimeError("Unexpected existing QMP socket")
# UEFI live-ISO configuration, following upstream iso/run_vm.sh.
# No host share, guest networking, USB passthrough or personal account.
cmd=["qemu-system-x86_64","-enable-kvm","-cpu","host","-smp","4","-m","6144",
     "-machine","q35,vmport=off","-name","DriveBridge Android 17 LAB",
     "-global","ICH9-LPC.disable_s3=1","-global","ICH9-LPC.disable_s4=1",
     "-device","virtio-vga-gl,xres=1280,yres=720","-display","sdl,gl=on",
     "-device","qemu-xhci","-device","usb-tablet","-device","usb-kbd",
     "-nic","none","-drive",f"if=pflash,format=raw,readonly=on,file={sys.argv[2]}",
     "-drive",f"if=pflash,format=raw,file={sys.argv[3]}",
     "-drive",f"file={iso},media=cdrom,readonly=on","-boot","d",
     "-qmp",f"unix:{sock},server=on,wait=off","-serial",f"file:{out/'serial.log'}",
     "-monitor","none","-no-reboot"]
report={"scope":"Linux x86_64 KVM guest baseline only; not nested Android host or ARM64 proof",
        "guest_claim":"Android 17 by upstream; runtime SDK not yet independently verified",
        "memory_mib":6144,"vcpus":4,"network":"none","frames":[],"boot_verified":False}
def save():
    (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
save()
with (out/"qemu.log").open("wb") as log:
    proc=subprocess.Popen(cmd,stdout=log,stderr=subprocess.STDOUT)
    try:
        for _ in range(40):
            if proc.poll() is not None: raise RuntimeError(f"QEMU exited {proc.returncode}")
            if sock.exists():break
            time.sleep(1)
        with socket.socket(socket.AF_UNIX,socket.SOCK_STREAM) as conn:
            conn.settimeout(20)
            conn.connect(str(sock))
            stream=conn.makefile("rwb")
            def receive():
                line=stream.readline()
                if not line: raise EOFError("QMP closed")
                return json.loads(line)
            def qmp(command,arguments=None):
                req={"execute":command}
                if arguments is not None:req["arguments"]=arguments
                stream.write((json.dumps(req)+"\n").encode());stream.flush()
                while True:
                    r=receive()
                    if "error" in r:raise RuntimeError(str(r["error"]))
                    if "return" in r:return r["return"]
            receive();qmp("qmp_capabilities")
            for i in range(13):
                if i:time.sleep(30)
                if proc.poll() is not None:raise RuntimeError(f"QEMU exited {proc.returncode}")
                ppm=out/f"guest-{i:02d}.ppm"
                qmp("screendump",{"filename":str(ppm)})
                if ppm.is_file() and ppm.stat().st_size>32:
                    from PIL import Image
                    with Image.open(ppm) as img:
                        png=ppm.with_suffix(".png")
                        img.save(png)
                        report["frames"].append({"file":png.name,"width":img.width,"height":img.height,"elapsed_seconds":i*30})
                    ppm.unlink()
                    print("ACTUAL_GUEST_FRAME",i,flush=True);save()
            report["outcome"]="CAPTURED_REQUIRES_VISUAL_AND_RUNTIME_REVIEW"
    except Exception as exc:
        report["error"]=str(exc)[:500]
        raise
    finally:
        proc.terminate()
        try:proc.wait(timeout=10)
        except subprocess.TimeoutExpired:proc.kill();proc.wait()
        save()
