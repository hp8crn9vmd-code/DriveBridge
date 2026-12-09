#!/usr/bin/env python3
"""Capture real guest display via QMP; no host files or network exposed to guest."""
import json
import hashlib
import os
import pathlib
import socket
import subprocess
import sys
import time

data=pathlib.Path(sys.argv[1]).resolve()
out=pathlib.Path("android17-arm64-evidence").resolve()
out.mkdir(exist_ok=True)
work=pathlib.Path(os.environ["RUNNER_TEMP"])/"android17-arm64-vm"
work.mkdir(exist_ok=True)
sock=work/"qmp.sock"
if sock.exists():raise RuntimeError("Unexpected existing QMP socket")
# Match upstream's ARM64 TCG profile, without networking, port forwarding,
# shared host files, guest root or recovery modifications.
cmd=["qemu-system-aarch64","-machine","virt,gic-version=3,highmem=off","-cpu","cortex-a76",
     "-accel","tcg,tb-size=1024,thread=multi","-smp","2","-m","2048",
     "-name","DriveBridge ARM64 Android 17 LAB",
     "-device","virtio-gpu-pci","-display","sdl,gl=off",
     "-device","qemu-xhci,id=usb-bus","-device","usb-tablet,bus=usb-bus.0",
     "-device","usb-mouse,bus=usb-bus.0","-device","usb-kbd,bus=usb-bus.0",
     "-device","virtio-serial","-device","virtio-rng-pci","-nic","none",
     "-drive",f"if=pflash,unit=0,format=raw,readonly=on,file={sys.argv[2]}",
     "-drive",f"if=pflash,unit=1,format=raw,file={sys.argv[3]}",
     "-device","virtio-blk-pci,drive=vda,bootindex=0",
     "-device","virtio-blk-pci,drive=vdb,bootindex=1",
     "-drive",f"file={data/'vda.qcow2'},format=qcow2,if=none,id=vda,discard=unmap,detect-zeroes=unmap",
     "-drive",f"file={data/'vdb.qcow2'},format=qcow2,if=none,id=vdb,discard=unmap,detect-zeroes=unmap",
     "-qmp",f"unix:{sock},server=on,wait=off","-serial",f"file:{out/'serial.log'}",
     "-monitor","none","-no-reboot"]
report={"scope":"Linux x86_64 host, ARM64 guest via software TCG; not Android phone host proof",
        "guest_claim":"LineageOS 24 Android 17 by pinned upstream; runtime SDK requires confirmation",
        "memory_mib":2048,"vcpus":2,"uefi_vars":"matching native AAVMF template; original UTM store retained unchanged","acceleration":"TCG","network":"none","frames":[],"boot_verified":False}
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
            from PIL import Image, ImageGrab
            report["capture_errors"]=[]
            report["observations"]=[]
            report["qemu_machine"]="virt,gic-version=3,highmem=off"
            report["cpu_model"]="cortex-a76"
            report["firmware_workaround"]="EDK2 #11962 / Ubuntu #2173906: avoid LPA2-capable max CPU with 2025.11 firmware"
            for name, command in (("block","query-block"),("cpus","query-cpus-fast")):
                (out/f"qmp-{name}.json").write_text(json.dumps(qmp(command),indent=2)+"\n")
            # A virgl/GL guest may temporarily have no QMP display surface.
            # Continue VM execution and capture the actual SDL window instead.
            for i in range(31):
                if i:time.sleep(30)
                if proc.poll() is not None:raise RuntimeError(f"QEMU exited {proc.returncode}")
                ppm=out/f"guest-{i:02d}.ppm"
                png=ppm.with_suffix(".png")
                status=qmp("query-status")
                report["observations"].append({"elapsed_seconds":i*30,"vm_status":status})
                try:
                    qmp("screendump",{"filename":str(ppm)})
                    if not ppm.is_file() or ppm.stat().st_size<=32:
                        raise RuntimeError("QMP returned no frame")
                    with Image.open(ppm) as img:
                        img.save(png)
                    method="qmp_framebuffer"
                except (RuntimeError, OSError) as exc:
                    report["capture_errors"].append({"elapsed_seconds":i*30,"qmp":str(exc)[:500]})
                    # Xvfb contains only the QEMU SDL display, no host desktop.
                    # Clearly distinguish window screenshots from guest framebuffer dumps.
                    try:
                        img=ImageGrab.grab(xdisplay=os.environ["DISPLAY"])
                        img.save(png)
                        method="xvfb_qemu_window"
                    except (RuntimeError,OSError,KeyError) as fallback:
                        report["capture_errors"].append({"elapsed_seconds":i*30,"xvfb":str(fallback)[:500]})
                        print("CAPTURE_UNAVAILABLE_VM_CONTINUES",i,flush=True)
                        save()
                        continue
                finally:
                    ppm.unlink(missing_ok=True)
                with Image.open(png) as img:
                    report["frames"].append({"file":png.name,"width":img.width,"height":img.height,"elapsed_seconds":i*30,"method":method,"pixel_sha256":hashlib.sha256(img.convert("RGB").tobytes()).hexdigest()})
                if i in (0,5,15,30):
                    diagnostic=qmp("human-monitor-command",{"command-line":"info registers"})
                    (out/f"cpu-registers-{i:02d}.txt").write_text(diagnostic)
                print("ACTUAL_GUEST_FRAME",i,method,flush=True)
                save()
            report["distinct_frames"]=len({f["pixel_sha256"] for f in report["frames"]})
            report["outcome"]="STATIC_DISPLAY_BOOT_UNVERIFIED" if report["distinct_frames"]<=1 else "CAPTURED_REQUIRES_VISUAL_AND_RUNTIME_REVIEW"
            print("ARM64_DISTINCT_FRAMES",report["distinct_frames"],flush=True)
            if report["distinct_frames"]<=1:
                raise RuntimeError("No changing guest framebuffer; Android boot not verified")
    except Exception as exc:
        report["error"]=str(exc)[:500]
        raise
    finally:
        proc.terminate()
        try:proc.wait(timeout=10)
        except subprocess.TimeoutExpired:proc.kill();proc.wait()
        save()
