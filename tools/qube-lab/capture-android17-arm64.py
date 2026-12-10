#!/usr/bin/env python3
"""Capture real guest display via QMP; optional restricted ADB transport for CI."""
import json
import hashlib
import os
import pathlib
import platform
import socket
import shutil
import subprocess
import sys
import time
from summarize_arm64_serial import summarize

data=pathlib.Path(sys.argv[1]).resolve()
out=pathlib.Path("android17-arm64-evidence").resolve()
out.mkdir(exist_ok=True)
work=pathlib.Path(os.environ["RUNNER_TEMP"])/"android17-arm64-vm"
work.mkdir(exist_ok=True)
sock=work/"qmp.sock"
if sock.exists():raise RuntimeError("Unexpected existing QMP socket")
# Match upstream's ARM64 TCG profile, without networking, port forwarding,
# shared host files, guest root or recovery modifications.
# Keep the 2 GiB baseline as the default; a separate diagnostic profile
# provides more resources without changing guest services or security.
profile=os.environ.get("DB_ARM64_PROFILE","baseline")
profiles={"baseline":(2048,2),"diagnostic":(6144,4),"scheduler-ab":(6144,2)}
if profile not in profiles:raise RuntimeError("Unknown ARM64 lab profile")
memory_mib,vcpus=profiles[profile]
# QEMU virt RAM starts at 1 GiB; highmem=off cannot map 6 GiB.
# Preserve the known-working low-memory baseline and enable highmem only for the diagnostic.
machine="virt,gic-version=3,highmem="+("on" if memory_mib>3072 else "off")
host_arch=platform.machine()
requested_accel=os.environ.get("DB_ARM64_ACCEL","tcg")
if requested_accel not in ("tcg","auto-native"):
    raise RuntimeError("Unsupported acceleration policy")
accel="tcg"
kvm_probe="not_requested"
if requested_accel=="auto-native":
    if host_arch not in ("aarch64","arm64"):
        raise RuntimeError("Native ARM64 experiment requires an ARM64 runner")
    if not os.access("/dev/kvm",os.R_OK|os.W_OK):
        kvm_probe="device_missing_or_inaccessible"
    else:
        # Validate actual KVM initialization with a disposable paused machine.
        # No guest image, networking, or permissions changes during the probe.
        try:
            result=subprocess.run(["qemu-system-aarch64","-machine","virt,gic-version=3",
                                   "-cpu","host","-accel","kvm","-m","128","-nodefaults",
                                   "-display","none","-serial","none","-monitor","none","-S"],
                                  capture_output=True,timeout=5)
            kvm_probe=f"initialization_exited_{result.returncode}"
            (out/"kvm-probe.log").write_bytes(result.stderr)
        except subprocess.TimeoutExpired:
            accel="kvm"
            kvm_probe="paused_machine_initialized"
cpu="host" if accel=="kvm" else "cortex-a76"
accel_arg="kvm" if accel=="kvm" else "tcg,tb-size=1024,thread=multi"
print("ARM64_HOST_ACCELERATION",host_arch,accel,kvm_probe,flush=True)
graphics=os.environ.get("DB_ARM64_GRAPHICS","2d")
if graphics not in ("2d","virgl-software-host"):
    raise RuntimeError("Unknown ARM64 graphics mode")
gpu="virtio-gpu-pci"
display="sdl,gl=off"
qemu_env=os.environ.copy()
renderer_workers=None
if graphics=="virgl-software-host":
    # Disposable, trusted pinned guest; no physical GPU passthrough.
    # Force the Linux host renderer to software, not the Android guest.
    if os.environ.get("LIBGL_ALWAYS_SOFTWARE")!="1":
        raise RuntimeError("VirGL LAB requires host software rendering")
    render_threads=os.environ.get("DB_ARM64_RENDER_THREADS")
    if render_threads is not None:
        renderer_workers=int(render_threads)
        if not 1<=renderer_workers<=len(os.sched_getaffinity(0)):
            raise RuntimeError("Software renderer worker count exceeds available host CPUs")
        qemu_env["LP_NUM_THREADS"]=str(renderer_workers)
    supported=subprocess.run(["qemu-system-aarch64","-device","help"],
                             capture_output=True,text=True,check=True,timeout=15)
    (out/"qemu-device-list.txt").write_text(supported.stdout+supported.stderr)
    if '"virtio-gpu-gl-pci"' not in supported.stdout+supported.stderr:
        raise RuntimeError("Requested VirGL PCI device not available")
    gpu="virtio-gpu-gl-pci"
    display="sdl,gl=on"
print("ARM64_GRAPHICS_PROFILE",graphics,gpu,display,flush=True)
cmd=["qemu-system-aarch64","-machine",machine,"-cpu",cpu,
     "-accel",accel_arg,"-smp",str(vcpus),"-m",str(memory_mib),
     "-name","DriveBridge ARM64 Android 17 LAB",
     "-device",gpu,"-display",display,
     "-device","qemu-xhci,id=usb-bus","-device","usb-tablet,bus=usb-bus.0",
     # Run 19 proved the relative USB mouse displaced the absolute tablet.
     "-device","usb-kbd,bus=usb-bus.0",
     "-device","virtio-serial","-device","virtio-rng-pci","-nic","none",
     "-drive",f"if=pflash,unit=0,format=raw,readonly=on,file={sys.argv[2]}",
     "-drive",f"if=pflash,unit=1,format=raw,file={sys.argv[3]}",
     "-device","virtio-blk-pci,drive=vda,bootindex=0",
     "-device","virtio-blk-pci,drive=vdb,bootindex=1",
     "-drive",f"file={data/'vda.qcow2'},format=qcow2,if=none,id=vda,discard=unmap,detect-zeroes=unmap",
     "-drive",f"file={data/'vdb.qcow2'},format=qcow2,if=none,id=vdb,discard=unmap,detect-zeroes=unmap",
     "-qmp",f"unix:{sock},server=on,wait=off","-serial",f"file:{out/'serial.log'}",
     "-monitor","none","-no-reboot"]
# Optional CI-only diagnostic transport. The guest cannot initiate external
# network connections, and the forwarded ADB port is bound only to loopback.
probe_enabled=os.environ.get("DB_GUEST_ADB_PROBE")=="1"
adb_env=os.environ.copy()
adb_started=False
adb_daemon=None
probe_port=15555
server_port=15038
if probe_enabled:
    if not shutil.which("adb"):raise RuntimeError("ADB executable missing")
    for port in (probe_port,server_port):
        with socket.socket(socket.AF_INET,socket.SOCK_STREAM) as check:
            check.bind(("127.0.0.1",port))
    cmd[cmd.index("-nic"):cmd.index("-nic")+2]=[
        "-device","virtio-net-pci,netdev=isolated,romfile=",
        "-netdev",f"user,id=isolated,restrict=on,hostfwd=tcp:127.0.0.1:{probe_port}-:5555"]
    adb_env.pop("ANDROID_ADB_SERVER_PORT",None)
    adb_env.pop("ANDROID_SERIAL",None)
    adb_env["ADB_SERVER_SOCKET"]=f"tcp:127.0.0.1:{server_port}"
    adb_env["HOME"]=str(work/"adb-home")
    pathlib.Path(adb_env["HOME"]).mkdir(exist_ok=False)
    adb_env.pop("ADB_VENDOR_KEYS",None)
    adb_env.pop("ANDROID_USER_HOME",None)
    adb_env.pop("ANDROID_SDK_HOME",None)

report={"scope":"Linux host ARM64 guest experiment; not Android phone host proof","host_arch":host_arch,"kvm_probe":kvm_probe,
        "guest_claim":"LineageOS 24 Android 17 by pinned upstream; runtime SDK requires confirmation",
        "memory_mib":memory_mib,"vcpus":vcpus,"resource_profile":profile,"uefi_vars":"matching native AAVMF template; original UTM store retained unchanged","acceleration":accel.upper(),"network":"none","frames":[],"boot_verified":False}
report["network"]="restricted user-mode; loopback-only ADB forward" if probe_enabled else "none"
report["graphics_profile"]=graphics
report["graphics_device_requested"]=gpu
report["graphics_display_requested"]=display
report["software_renderer_threads_requested"]=renderer_workers
report["adb_observations"]=[]
report["adb_server_status"]="not_requested" if not probe_enabled else "pending"
def probe_guest(i):
    entry={"frame":i}
    try:
        endpoint=f"127.0.0.1:{probe_port}"
        connected=subprocess.run(["adb","connect",endpoint],env=adb_env,text=True,capture_output=True,timeout=10)
        entry["connect"]=connected.stdout.strip()[:300]
        state=subprocess.run(["adb","-s",endpoint,"get-state"],env=adb_env,text=True,capture_output=True,timeout=10)
        entry["state"]=(state.stdout.strip() or state.stderr.strip())[:300]
        if state.returncode==0 and state.stdout.strip()=="device":
            dest=out/f"adb-probe-{i:02d}"
            verifier=pathlib.Path(__file__).with_name("verify-guest-runtime.py")
            result=subprocess.run([sys.executable,str(verifier),"--probe-only","--serial",endpoint,"--out",str(dest)],
                                  env=adb_env,text=True,capture_output=True,timeout=60)
            entry["probe_exit"]=result.returncode
            if (dest/"report.json").is_file():
                entry["guest_report"]=str(dest.relative_to(out)/"report.json")
    except (OSError,subprocess.TimeoutExpired) as exc:
        entry["error"]=str(exc)[:300]
    report["adb_observations"].append(entry)
    print("GUEST_ADB_OBSERVATION",json.dumps(entry),flush=True)

def input_guest_observation(stage):
    """Bounded read-only snapshot on the existing isolated, authorized ADB endpoint."""
    entry={"stage":stage,"status":"unavailable","delivery_verified":False}
    if not adb_started:
        entry["reason"]="isolated_adb_not_ready"
        return entry
    endpoint=f"127.0.0.1:{probe_port}"
    try:
        state=subprocess.run(["adb","-s",endpoint,"get-state"],env=adb_env,
                             capture_output=True,text=True,timeout=4)
        if state.returncode!=0 or state.stdout.strip()!="device":
            entry["reason"]="guest_not_authorized_or_not_ready"
            return entry
        # Never enable adbd, accept a key, or send additional Android input.
        command="dumpsys input; echo DB_ACTIVITY_SNAPSHOT; dumpsys activity activities"
        result=subprocess.run(["adb","-s",endpoint,"shell",command],env=adb_env,
                              capture_output=True,text=True,timeout=12)
        raw=result.stdout
        filename=f"arm64-input-{stage}.txt"
        (out/filename).write_text(raw[:262144])
        entry.update(status="observed" if result.returncode==0 else "command_failed",
                     returncode=result.returncode,file=filename,
                     truncated=len(raw)>262144,stderr=result.stderr[:500])
        # Focus/dispatch state is diagnostic evidence, not proof of a particular event.
        entry["focus_lines"]=[line.strip()[:500] for line in raw.splitlines()
            if any(marker in line for marker in ("FocusedApplication","FocusedWindow",
                "FocusedApplications","FocusedWindows","DispatchEnabled","DispatchFrozen",
                "topResumedActivity","mResumedActivity"))][:40]
    except (OSError,subprocess.TimeoutExpired) as exc:
        entry["reason"]=str(exc)[:300]
    return entry

def reviewed_anr_match(signature):
    return {
        ("3af5eb82a0bd8bcf959d8a29a2218f4b2bf9658bc3ad601a630662c68e9bbc24",
         "8e3baf901a8b09a36bf6474420fbd579c5a821c21dcf8c876855b52293175002"):("systemui",463,466),
        # Run 22: artifact 16285775380, identical regions in frames 15,20,30,60,90.
        ("e5289c009b7dbc1197c971883fa1e71e800744bbe7318aa54485c0cb7bc8b7f5",
         "0c194660b8fc4fbf5d7ee840c055b1be7d13083eebbb0a22e2bcb713883208ff"):("system_process",463,449),
        # Native ARM64 TCG run 48310188316, artifact 16292115704. The
        # dialog is 16 pixels lower in frame 11; match only the reviewed pairs.
        ("f0f349b5d95b01e08bc6878e9740a02f70d224026dc8dfeb18af9bc0c07b271a",
         "8e3baf901a8b09a36bf6474420fbd579c5a821c21dcf8c876855b52293175002"):("system_process",463,466),
        ("e5289c009b7dbc1197c971883fa1e71e800744bbe7318aa54485c0cb7bc8b7f5",
         "2fd022b1170e6346bb73fd56d558c92ab93bebb12756b44f2bee60b41e180a56"):("system_process",463,449),
        # Artifact 16295104813: System UI dialog over the Language screen.
        ("db1653e22d4927bf546e40a26c113b8bd8465a9a25367b5010e215d7af6f9e9a",
         "a3ff139211376322dab726475382900d1f0e2b6ebea04faa02c7dfd1653de374"):("systemui",463,452),
    }.get(tuple(signature))

def reviewed_xvfb_rectangle(size,bbox):
    # Content fallback is valid only for the exact isolated run-22 geometry.
    return tuple(size)==(2560,1440) and bbox==(960,480,2240,1280)


def reviewed_language_target(frame):
    # Artifact 16293620852: Language heading and the two top choices, excluding
    # dynamic status bar content. The target lies inside English (United States).
    if frame.size != (1280, 800) or frame.mode != "RGB":
        return None
    regions = ((40,105,350,160), (680,110,1235,165), (680,165,1235,220))
    signature = tuple(hashlib.sha256(frame.crop(rect).tobytes()).hexdigest() for rect in regions)
    if signature == (
        "5c44a3d5add9ae8b0db98af98e52574632c3931680686c0e8c24db7279b37577",
        "66ef5cc5913ee970d7bc878721a63b2fc8dd67cc4a2180c0f7d0e963a97e93ab",
        "04b4bf6120086d26a1856a34ccc3c82e37801ef80fa293f1ae5e144c9ed24c39",
    ):
        return 950, 138
    return None


def reviewed_offline_setup_target(frame):
    # Artifacts 16325066685 and 16325704567: Internet heading and both reviewed button layouts.
    if frame.size != (1280, 800) or frame.mode != "RGB":
        return None
    heading = hashlib.sha256(frame.crop((40,104,225,160)).tobytes()).hexdigest()
    if heading != "06ab12292f126b53d05708efd7952314e3336b30316077542f59b378b379e553":
        return None
    for y, skip, next_disabled in (
        (732, "ea73fc3aca9ac87198431b2ecd881e25ad602abf3fde611ee653aaa6a9629966",
              "ae5004aeb0077bfee35d50913905d8349ce1cc06a67307a69ddbfceef52a94ae"),
        (764, "4ec896897b63323be8f70d50ad33bb87e578df79596e4dac1ed45dca17d9f1a4",
              "c93aeec3c1f6debec06fb5cea30e172758ae418b54086a049ff66d46dc39c533"),
    ):
        regions = ((668,y-37,955,y+39), (955,y-37,1240,y+39))
        signature = tuple(hashlib.sha256(frame.crop(rect).tobytes()).hexdigest() for rect in regions)
        if signature == (skip, next_disabled):
            return 813, y
    return None


def reviewed_date_setup_target(frame):
    # Artifacts 16329499531 and 16367182188: match both observed Next positions.
    # Leave the displayed date and time out of the comparison.
    if frame.size != (1280, 800) or frame.mode != "RGB":
        return None
    heading = ((40,103,300,167), (45,168,440,215))
    signature = tuple(hashlib.sha256(frame.crop(rect).tobytes()).hexdigest() for rect in heading)
    if signature != (
        "9ecbfffb73e36b969b3e21db2360e7795a695603d0209939a82819d63ce02325",
        "5264e7954da4c298d6be54322068793e69dc6a8cd5fc5d47f0dfa7e14fce724e",
    ):
        return None
    for y in (732, 764):
        controls = ((930,y-14,978,y+15), (670,y-30,705,y+29))
        signature = tuple(hashlib.sha256(frame.crop(rect).tobytes()).hexdigest() for rect in controls)
        if signature == (
            "d5e3f865d02395c90b49d4a97e7ea2ac8c08e99859dd282f346626617a6d7bc0",
            "a495ee791d2e5e10b386273198d2299b0f80daf6971892320b12118d682de788",
        ):
            return 954, y
    return None


def reviewed_restore_setup_target(frame):
    # Runs 14 and 15: the old hashes were for the upper button edges,
    # not the label centers. The real Skip center was (813, 764).
    if frame.size != (1280, 800) or frame.mode != "RGB":
        return None
    heading = ((40,103,455,161), (45,168,610,223))
    if tuple(hashlib.sha256(frame.crop(rect).tobytes()).hexdigest() for rect in heading) != (
        "98f6e6b10feaef38ce2607fed0b480ee51cb984926cf86fc07a926e08403b26a",
        "db05fdb0ea785d8b43ef054abdb88e30adb79b2132e53808588e2fd12a33c758",
    ):
        return None
    matches = []
    for y in (732, 764):
        # Require both actual text regions AND both complete button interiors.
        # Exact matching intentionally rejects changes, overlays and unknown layouts.
        controls = ((790,y-16,839,y+16), (1040,y-15,1150,y+15),
                    (676,y-28,950,y+28), (958,y-28,1232,y+28))
        if tuple(hashlib.sha256(frame.crop(rect).tobytes()).hexdigest() for rect in controls) == (
            "329e622887341e81819b05b234cf5957479d86b852c2cdd6e28d8f19b7bdc4ad",
            "d852ec7c2bbcb02e66c85dff581fcf173296460c478e7a268a8948b43d5a64b0",
            "6ec00bdaeb1dc4bab1f97400ab4d2b9e32300b9d23c5e56c15412ca5c83ad191",
            "f158992705e8d5c953bf6412a5bcf580ba356f1cf5a468b93e66621f5525d98d",
        ):
            matches.append((813, y))
    return matches[0] if len(matches) == 1 else None


def save():
    (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
save()
with (out/"qemu.log").open("wb") as log:
    proc=subprocess.Popen(cmd,stdout=log,stderr=subprocess.STDOUT,env=qemu_env)
    started=time.monotonic()
    report["host_available_cpus"]=len(os.sched_getaffinity(0))
    report["host_cpu_count"]=os.cpu_count()
    report["qemu_command"]=cmd
    for name in ("cpu.max","memory.max","cpu.stat"):
        p=pathlib.Path("/sys/fs/cgroup")/name
        if p.is_file(): (out/("host-"+name+".txt")).write_text(p.read_text())
    save()
    try:
        if probe_enabled:
            # ADB_SERVER_SOCKET selects a remote client endpoint; it does not
            # start a daemon there. Launch an owned daemon with an explicit
            # local listening socket and wait for its readiness.
            server_env=adb_env.copy()
            server_env.pop("ADB_SERVER_SOCKET",None)
            try:
                with (out/"adb-daemon.log").open("wb") as adb_log:
                    adb_daemon=subprocess.Popen(["adb","-L",f"tcp:{server_port}","server","nodaemon"],
                                               env=server_env,stdout=adb_log,stderr=subprocess.STDOUT)
                deadline=time.monotonic()+15
                while time.monotonic()<deadline:
                    if adb_daemon.poll() is not None:
                        raise RuntimeError(f"ADB daemon exited {adb_daemon.returncode}")
                    try:
                        with socket.create_connection(("127.0.0.1",server_port),timeout=1):
                            pass
                        response=subprocess.run(["adb","devices"],env=adb_env,capture_output=True,text=True,timeout=3)
                        if response.returncode==0 and "List of devices attached" in response.stdout:
                            # Without -a, ADB defaults to loopback. Verify the actual
                            # listener rather than assuming it is private.
                            listeners=subprocess.check_output(["ss","-H","-ltn",f"sport = :{server_port}"],text=True,timeout=3)
                            addresses=[line.split()[3] for line in listeners.splitlines() if line.strip()]
                            if not addresses or not all(a in (f"127.0.0.1:{server_port}",f"[::1]:{server_port}") for a in addresses):
                                adb_daemon.terminate()
                                raise RuntimeError("ADB listener is not confined to loopback")
                            report["adb_listeners"]=addresses
                            adb_started=True
                            break
                    except (OSError,subprocess.TimeoutExpired):
                        pass
                    time.sleep(0.5)
                if not adb_started:
                    raise RuntimeError("ADB daemon did not become ready")
                report["adb_server_status"]="ready"
                print("ISOLATED_ADB_DAEMON_READY",flush=True)
            except (OSError,RuntimeError) as exc:
                report["adb_server_status"]="unavailable"
                report["adb_server_error"]=str(exc)[:500]
                print("ADB_DIAGNOSTIC_UNAVAILABLE_VM_CONTINUES",str(exc),flush=True)
            save()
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
            def guarded_absolute_click(pixel_x,pixel_y,width,height,evidence,drag_to=None):
                # QMP acknowledgement proves transport acceptance, not Android delivery.
                evidence["transport"]="qmp-absolute"
                evidence["guest_pixel"]=[pixel_x,pixel_y]
                evidence["qmp_mice"]=qmp("query-mice")
                pointers=[m for m in evidence["qmp_mice"] if m.get("absolute") is True]
                if len(pointers)!=1:
                    raise RuntimeError("No unique absolute guest pointer")
                selected=pointers[0]
                if selected.get("current") is not True:
                    index=selected.get("index")
                    if type(index) is not int or index<0:
                        raise RuntimeError("Invalid absolute pointer index")
                    # QEMU HMP mouse_set selects a mouse by query-mice index.
                    evidence["pointer_selection_response"]=qmp("human-monitor-command",{"command-line":f"mouse_set {index}"})
                    evidence["qmp_mice_after_selection"]=qmp("query-mice")
                    active=[m for m in evidence["qmp_mice_after_selection"] if m.get("current") is True]
                    if len(active)!=1 or active[0].get("absolute") is not True or active[0].get("index")!=index:
                        raise RuntimeError("Absolute pointer selection not verified")
                    selected=active[0]
                elif sum(m.get("current") is True for m in evidence["qmp_mice"])!=1:
                    raise RuntimeError("Ambiguous active guest pointer")
                evidence["selected_pointer"]=selected
                print("ARM64_SELECTED_ABSOLUTE_POINTER",json.dumps(selected),flush=True)
                def absolute_axis(pixel,extent):
                    if extent<2 or not 0<=pixel<extent:raise ValueError("Input outside guest screen")
                    return round(pixel*32767/(extent-1))
                norm_x,norm_y=absolute_axis(pixel_x,width),absolute_axis(pixel_y,height)
                if drag_to is not None:
                    end_x,end_y=absolute_axis(drag_to[0],width),absolute_axis(drag_to[1],height)
                    evidence["guest_drag_end"]=list(drag_to)
                evidence["normalized_pointer"]=[norm_x,norm_y]
                evidence["qmp_acknowledged"]=False
                qmp("input-send-event",{"events":[
                    {"type":"abs","data":{"axis":"x","value":norm_x}},
                    {"type":"abs","data":{"axis":"y","value":norm_y}}]})
                time.sleep(0.15)
                qmp("input-send-event",{"events":[{"type":"btn","data":{"button":"left","down":True}}]})
                try:
                    if drag_to is None:
                        time.sleep(0.15)
                    else:
                        for part in range(1,11):
                            qmp("input-send-event",{"events":[
                                {"type":"abs","data":{"axis":"x","value":round(norm_x+(end_x-norm_x)*part/10)}},
                                {"type":"abs","data":{"axis":"y","value":round(norm_y+(end_y-norm_y)*part/10)}}]})
                            time.sleep(0.045)
                finally:qmp("input-send-event",{"events":[{"type":"btn","data":{"button":"left","down":False}}]})
                evidence["qmp_acknowledged"]=True
            from PIL import Image, ImageGrab
            report["capture_errors"]=[]
            welcome_enabled=os.environ.get("DB_ARM64_WELCOME_INPUT")=="1"
            report["welcome_input"]={"status":"not_attempted" if welcome_enabled else "disabled"}
            language_enabled=welcome_enabled and os.environ.get("DB_ARM64_LANGUAGE_INPUT")=="1"
            report["language_input"]={"status":"not_attempted" if language_enabled else "disabled"}
            offline_enabled=(language_enabled and report["network"]=="none" and
                             os.environ.get("DB_ARM64_OFFLINE_SETUP")=="1")
            report["offline_setup_input"]={"status":"not_attempted" if offline_enabled else "disabled"}
            date_enabled=offline_enabled and os.environ.get("DB_ARM64_DATE_INPUT")=="1"
            report["date_setup_input"]={"status":"not_attempted" if date_enabled else "disabled"}
            skip_restore_enabled=date_enabled and os.environ.get("DB_ARM64_SKIP_RESTORE")=="1"
            report["restore_setup_input"]={"status":"not_attempted" if skip_restore_enabled else "disabled"}
            wizard_enabled=skip_restore_enabled and os.environ.get("DB_ARM64_FINISH_SETUP")=="1"
            wizard_steps=("location","features","protect","lock-confirmation","theme","navigation","tutorial")
            report["reviewed_wizard_steps"]={}
            if wizard_enabled:
                from arm64_setup_wizard import (
                    reviewed_home_settings_target, reviewed_settings_screen,
                    reviewed_setup_control, reviewed_system_wait_control,
                )
                report["reviewed_wizard_steps"]={name:{"status":"not_attempted"} for name in wizard_steps}
            home_enabled=wizard_enabled and os.environ.get("DB_ARM64_VERIFY_HOME")=="1"
            home={"status":"not_attempted" if home_enabled else "disabled"}
            report["home_interaction"]=home
            offline_setup_steps=(
                ("offline-setup", "language_input", "offline_setup_input", reviewed_offline_setup_target),
                ("date-setup", "offline_setup_input", "date_setup_input", reviewed_date_setup_target),
                ("restore-setup", "date_setup_input", "restore_setup_input", reviewed_restore_setup_target),
            )
            report["systemui_anr"]={"observed":False,"wait_attempted":False,"dialogs":{}}
            report["observations"]=[]
            report["qemu_machine"]=machine
            report["cpu_model"]=cpu
            report["firmware_workaround"]="Cortex-A76 TCG baseline avoids max CPU LPA2 issue" if accel=="tcg" else "native KVM host CPU; compatibility requires review"
            for name, command in (("block","query-block"),("cpus","query-cpus-fast")):
                (out/f"qmp-{name}.json").write_text(json.dumps(qmp(command),indent=2)+"\n")
            # A virgl/GL guest may temporarily have no QMP display surface.
            # Continue VM execution and capture the actual SDL window instead.
            samples=int(os.environ.get("DB_ARM64_SAMPLES","31"))
            if not 31<=samples<=91:raise RuntimeError("Invalid capture sample count")
            report["capture_window_seconds"]=(samples-1)*30
            for i in range(samples):
                if i:time.sleep(30)
                if proc.poll() is not None:raise RuntimeError(f"QEMU exited {proc.returncode}")
                ppm=out/f"guest-{i:02d}.ppm"
                png=ppm.with_suffix(".png")
                status=qmp("query-status")
                report["observations"].append({"elapsed_seconds":round(time.monotonic()-started,2),"vm_status":status})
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
                    report["frames"].append({"file":png.name,"width":img.width,"height":img.height,"elapsed_seconds":round(time.monotonic()-started,2),"method":method,"pixel_sha256":hashlib.sha256(img.convert("RGB").tobytes()).hexdigest()})
                if i in (0,5,15,30,60,samples-1):
                    diagnostic=qmp("human-monitor-command",{"command-line":"info registers"})
                    (out/f"cpu-registers-{i:02d}.txt").write_text(diagnostic)
                welcome_pending=report["welcome_input"]["status"]=="not_attempted"
                language_pending=report["language_input"]["status"]=="not_attempted"
                offline_pending=any(report[field]["status"] in ("not_attempted","retry_pending") for _, _, field, _ in offline_setup_steps)
                wizard_pending=any(step["status"]=="not_attempted" for step in report["reviewed_wizard_steps"].values())
                home_pending=home_enabled and home["status"]!="verified"
                # Keep observing the same verified guest window through setup.
                if welcome_enabled and (welcome_pending or language_pending or offline_pending or wizard_pending or home_pending):
                    geometry=None
                    capture_box=None
                    welcome_shot=None
                    width,height=1280,800
                    if method=="qmp_framebuffer":
                        # Use the same guest capture source before and after the click.
                        # Exact dimensions and reviewed region hashes remain mandatory.
                        with Image.open(png) as frame:
                            valid_size=frame.size==(width,height)
                        if valid_size:
                            capture_box=(0,0,width,height)
                            def welcome_shot():
                                shot=out/"welcome-probe.ppm"
                                try:
                                    shot.unlink(missing_ok=True)
                                    qmp("screendump",{"filename":str(shot)})
                                    with Image.open(shot) as frame:
                                        if frame.size!=(width,height):
                                            raise RuntimeError("Guest framebuffer dimensions changed")
                                        return frame.convert("RGB")
                                finally:
                                    shot.unlink(missing_ok=True)
                    elif method=="xvfb_qemu_window":
                        # SDL title varies by host. Identify windows by the launched
                        # QEMU process, not an exact title string.
                        windows=subprocess.run(["xdotool","search","--onlyvisible","--pid",str(proc.pid)],
                            capture_output=True,text=True,timeout=5).stdout.split()
                        report["welcome_input"]["visible_qemu_windows"]=len(windows)
                        candidates=[]
                        for win in windows:
                            try:
                                raw=subprocess.check_output(["xdotool","getwindowgeometry","--shell",win],text=True,timeout=5)
                                fields=dict(line.split("=",1) for line in raw.splitlines() if "=" in line)
                                if all(fields.get(k,"").isdigit() for k in ("X","Y","WIDTH","HEIGHT")):
                                    wx,wy,ww,wh=(int(fields[k]) for k in ("X","Y","WIDTH","HEIGHT"))
                                    if (ww,wh)==(width,height) and wx+ww<=2560 and wy+wh<=1440:
                                        candidates.append((win,raw,(wx,wy,wx+ww,wy+wh)))
                            except (OSError,subprocess.SubprocessError):
                                continue
                        if len(candidates)==1:
                            win,geometry,capture_box=candidates[0]
                            report["welcome_input"]["window_locator"]="qemu_pid"
                            def welcome_shot():
                                current=subprocess.check_output(["xdotool","getwindowgeometry","--shell",win],text=True,timeout=5)
                                if current!=geometry:
                                    raise RuntimeError("Guest window geometry changed")
                                screen=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB")
                                if capture_box[0]<0 or capture_box[1]<0 or capture_box[2]>screen.width or capture_box[3]>screen.height:
                                    raise RuntimeError("Reviewed guest capture rectangle outside host display")
                                return screen.crop(capture_box)
                        elif not candidates:
                            # Run 22: isolated Xvfb contains the QEMU display at
                            # (960,480)-(2240,1280), but title search found no window.
                            # Require that exact content rectangle and reviewed pixel
                            # signatures below. Never send host desktop input.
                            with Image.open(png) as frame:
                                bbox=frame.convert("RGB").getbbox()
                                frame_size=frame.size
                            report["welcome_input"]["last_content_bbox"]=bbox
                            if reviewed_xvfb_rectangle(frame_size,bbox):
                                capture_box=bbox
                                report["welcome_input"]["window_locator"]="reviewed_isolated_xvfb_content"
                                def welcome_shot():
                                    screen=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB")
                                    if not reviewed_xvfb_rectangle(screen.size,screen.getbbox()) or screen.getbbox()!=capture_box:
                                        raise RuntimeError("Reviewed isolated guest rectangle changed")
                                    return screen.crop(capture_box)
                    if welcome_shot is not None:
                        def welcome_hashes(img):
                            return tuple(hashlib.sha256(img.crop(r).tobytes()).hexdigest()
                                         for r in ((45,665,660,740),(1028,635,1238,741)))
                        before=welcome_shot()
                        # Wait once per reviewed setup stage and at most twice per process.
                        # Never close a system process or count input as a boot pass.
                        anr_signature=tuple(hashlib.sha256(before.crop(r).tobytes()).hexdigest()
                                           for r in ((385,345,670,385),(388,445,525,488)))
                        match=reviewed_anr_match(anr_signature)
                        if match is None and wizard_enabled:
                            match=reviewed_system_wait_control(before)
                        if match is not None:
                            anr_kind,wait_x,wait_y=match
                            anr_report=report["systemui_anr"]
                            anr_report["observed"]=True
                            dialogs=anr_report["dialogs"]
                            wait_key=anr_kind
                            wait_limit=1
                            if wizard_enabled:
                                earlier_steps=[report["welcome_input"],report["language_input"]]
                                earlier_steps.extend(report[field] for _, _, field, _ in offline_setup_steps)
                                earlier_steps.extend(report["reviewed_wizard_steps"].values())
                                progress=sum(step["status"]=="input_sent_visual_review_required" for step in earlier_steps)
                                wait_key=f"{anr_kind}-step-{progress}"
                                wait_limit=2
                            wait_count=sum(item["kind"]==anr_kind and item["wait_attempted"] for item in dialogs.values())
                            if wait_key not in dialogs and wait_count<wait_limit:
                                # Re-read the exact modal before injecting input; a slow
                                # label check may outlive a transient system dialog.
                                fresh=welcome_shot()
                                if fresh.tobytes()!=before.tobytes():
                                    anr_report["stale_dialog_guard_rejections"]=anr_report.get("stale_dialog_guard_rejections",0)+1
                                    save()
                                    continue
                                before=fresh
                                dialog={"kind":anr_kind,"wait_attempted":True}
                                dialogs[wait_key]=dialog
                                dialog["region_sha256"]=list(anr_signature)
                                dialog["before_file"]=f"arm64-{wait_key}-anr-before-wait.png"
                                before.save(out/dialog["before_file"])
                                anr_report["wait_attempted"]=True
                                save()
                                try:
                                    guarded_absolute_click(wait_x,wait_y,width,height,dialog)
                                except (RuntimeError,ValueError,OSError,EOFError) as exc:
                                    dialog["input_error"]=str(exc)[:500]
                                    save()
                                    raise
                                print("ARM64_REVIEWED_ANR_WAIT_SENT",anr_kind,flush=True)
                                time.sleep(10)
                                before=welcome_shot()
                                dialog["after_file"]=f"arm64-{wait_key}-anr-after-wait.png"
                                before.save(out/dialog["after_file"])
                                save()
                            # A reviewed modal owns input while present. Recheck
                            # the underlying setup on a later unobstructed capture.
                            save()
                            continue
                        expected=("9c6cb1d1a2b9b1520545edaf33a11ffbb8e14fcdfd94901167bd14328377b97c",
                                  "81dafca3ff95a28b4b1c65b3e506eb758214576abb2088a564fae169a3befde4")
                        if welcome_pending and welcome_hashes(before)==expected:
                            before.save(out/"arm64-before-start.png")
                            report["welcome_input"]={"status":"matched","frame":i,"window_geometry":geometry,"capture_method":method,"after_frames":[]}
                            save()
                            # Keep screen crop immutable; QMP coordinates are separate.
                            report["welcome_input"]["capture_box"]=list(capture_box)
                            report["welcome_input"]["guest_delivery_verified"]=False
                            report["welcome_input"]["guest_observations"]=[input_guest_observation("before-start")]
                            save()
                            # A slow diagnostic must not cause an unreviewed click.
                            before=welcome_shot()
                            if welcome_hashes(before)!=expected:
                                report["welcome_input"]["status"]="not_attempted"
                                report["welcome_input"]["guard_invalidated"]=True
                                save()
                                continue
                            before.save(out/"arm64-before-start.png")
                            guarded_absolute_click(1130,687,width,height,report["welcome_input"])
                            save()
                            print("ARM64_QMP_ABSOLUTE_INPUT_ACKNOWLEDGED",flush=True)
                            report["welcome_input"]["status"]="input_sent_visual_review_required"
                            print("ARM64_GUEST_WELCOME_START_CLICK_SENT",flush=True)
                            click_finished=time.monotonic()
                            for delay in (3,10,30):
                                time.sleep(max(0,click_finished+delay-time.monotonic()))
                                observed=welcome_shot()
                                actual_delay=round(time.monotonic()-click_finished,3)
                                name=f"arm64-after-start-{delay}s.png"
                                observed.save(out/name)
                                hashes=welcome_hashes(observed)
                                report["welcome_input"]["after_frames"].append({
                                    "file":name,"target_delay_seconds":delay,"actual_delay_seconds":actual_delay,
                                    "region_sha256":list(hashes),"regions_changed":hashes!=expected})
                                save()
                            report["welcome_input"]["guest_observations"].append(input_guest_observation("after-start"))
                            report["welcome_input"]["persistent_visual_change_candidate"]=all(
                                f["regions_changed"] for f in report["welcome_input"]["after_frames"]
                                if f["target_delay_seconds"] in (10,30))
                            save()
                        if language_pending and report["welcome_input"]["status"]=="input_sent_visual_review_required":
                            lang=report["language_input"]
                            current=welcome_shot()
                            target=reviewed_language_target(current)
                            if target is not None:
                                fresh=welcome_shot()
                                if fresh.tobytes()!=current.tobytes():
                                    lang["stale_control_guard_rejections"]=lang.get("stale_control_guard_rejections",0)+1
                                    save()
                                    continue
                                current=fresh
                                current.save(out/"arm64-before-language.png")
                                guarded_absolute_click(*target,width,height,lang)
                                lang["status"]="input_sent_visual_review_required"
                                lang["after_frames"]=[]
                                print("ARM64_GUEST_ENGLISH_CLICK_SENT",flush=True)
                                save()
                                after_click=time.monotonic()
                                for delay in (3,10,30):
                                    time.sleep(max(0,after_click+delay-time.monotonic()))
                                    followup=welcome_shot()
                                    name=f"arm64-after-language-{delay}s.png"
                                    followup.save(out/name)
                                    lang["after_frames"].append({
                                        "file":name, "target_delay_seconds":delay,
                                        "regions_changed":reviewed_language_target(followup) is None,
                                    })
                                    save()
                        def capture_setup_action(label,step,current,target,drag,match):
                            # Conservative full-frame guard: never inject an action
                            # from a stale observation. Retry on a later sample.
                            fresh=welcome_shot()
                            if fresh.size!=current.size or fresh.tobytes()!=current.tobytes():
                                step["stale_control_guard_rejections"]=step.get("stale_control_guard_rejections",0)+1
                                save()
                                return False
                            current=fresh
                            attempt=step.get("attempt_count",0)+1
                            # Retain both attempts, rather than overwrite the first evidence.
                            suffix="" if attempt==1 else f"-retry-{attempt-1}"
                            current.save(out/f"arm64-before-{label}{suffix}.png")
                            if attempt>1:
                                step.setdefault("prior_attempts",[]).append({
                                    "attempt":attempt-1,"guest_pixel":step.get("guest_pixel"),
                                    "after_frames":step.get("after_frames",[]),
                                    "qmp_acknowledged":step.get("qmp_acknowledged",False),
                                })
                            step["attempt_count"]=attempt
                            guarded_absolute_click(*target,width,height,step,drag_to=drag)
                            step.update(status="input_sent_visual_review_required",after_frames=[])
                            print(f"ARM64_GUEST_{label.upper().replace('-', '_')}_CLICK_SENT",flush=True)
                            save()
                            after_click=time.monotonic()
                            for delay in (3,10,30):
                                time.sleep(max(0,after_click+delay-time.monotonic()))
                                followup=welcome_shot()
                                name=f"arm64-after-{label}{suffix}-{delay}s.png"
                                followup.save(out/name)
                                step["after_frames"].append({
                                    "file":name, "target_delay_seconds":delay,
                                    "regions_changed":match(followup) is None,
                                })
                                save()
                            # Run 14: Skip was acknowledged, but the exact Restore
                            # page reappeared at 30s and remained for all later frames.
                            # Permit one bounded retry only on the reviewed Skip control.
                            if label=="restore-setup" and match(followup) is not None:
                                step["status"]="retry_pending" if attempt<2 else "reviewed_control_stalled"
                                step["same_page_after_30s"]=True
                                step["retry_not_before_monotonic"]=time.monotonic()+30
                                save()
                                return False
                            return True
                        for label, prerequisite, field, match in offline_setup_steps:
                            step=report[field]
                            if step["status"] not in ("not_attempted","retry_pending") or report[prerequisite]["status"]!="input_sent_visual_review_required":
                                continue
                            current=welcome_shot()
                            target=match(current)
                            if step["status"]=="retry_pending":
                                if time.monotonic()<step["retry_not_before_monotonic"]:
                                    continue
                                if target is None:
                                    # A later screen can arrive without another input.
                                    # Leave delivery unverified; the next page's guard
                                    # is the independent visual progression check.
                                    step["status"]="input_sent_visual_review_required"
                                    save()
                                    continue
                                time.sleep(2)
                                fresh=welcome_shot()
                                if match(fresh)!=target or fresh.tobytes()!=current.tobytes():
                                    step["retry_guard_rejections"]=step.get("retry_guard_rejections",0)+1
                                    save()
                                    continue
                                current=fresh
                            if target is not None:
                                if not capture_setup_action(label,step,current,target,None,match):
                                    break
                        if wizard_pending and report["restore_setup_input"]["status"]=="input_sent_visual_review_required":
                            for name,step in report["reviewed_wizard_steps"].items():
                                if step["status"]!="not_attempted":
                                    continue
                                current=welcome_shot()
                                control=reviewed_setup_control(current,name)
                                if control is None:
                                    break
                                target,drag=control
                                if not capture_setup_action(name,step,current,target,drag,
                                                     lambda frame:reviewed_setup_control(frame,name)):
                                    break
                        if home_pending and report["reviewed_wizard_steps"]["tutorial"]["status"]=="input_sent_visual_review_required":
                            if home["status"]=="not_attempted":
                                current=welcome_shot()
                                target=reviewed_home_settings_target(current)
                                if target is not None and not reviewed_settings_screen(current):
                                    capture_setup_action("home-settings",home,current,target,None,reviewed_home_settings_target)
                                    home["settings_frames"]=[]
                            if home["status"]=="input_sent_visual_review_required":
                                current=welcome_shot()
                                if reviewed_settings_screen(current):
                                    name=f"arm64-home-settings-observed-{i:02d}.png"
                                    current.save(out/name)
                                    home["settings_frames"].append(name)
                                else:
                                    home["settings_frames"].clear()
                                if home.get("qmp_acknowledged") and len(home["settings_frames"])>=2:
                                    home["status"]="verified"
                                    print("ARM64_GUEST_HOME_SETTINGS_INTERACTION_VERIFIED",flush=True)
                                    save()
                                    break
                print("ACTUAL_GUEST_FRAME",i,method,flush=True)
                if adb_started and i in (2,5,10,20,30,45,60,75,samples-1):
                    probe_guest(i)
                save()
            if welcome_enabled and (report["welcome_input"]["status"]!="input_sent_visual_review_required" or
                not report["welcome_input"].get("persistent_visual_change_candidate",False)):
                raise RuntimeError("Persistent ARM64 welcome visual change candidate not observed")
            if language_enabled and report["language_input"]["status"]!="input_sent_visual_review_required":
                raise RuntimeError("Reviewed ARM64 language screen not observed")
            if offline_enabled and report["offline_setup_input"]["status"]!="input_sent_visual_review_required":
                raise RuntimeError("Reviewed ARM64 offline setup screen not acted on")
            if date_enabled and report["date_setup_input"]["status"]!="input_sent_visual_review_required":
                raise RuntimeError("Reviewed ARM64 Date & Time screen not acted on")
            if skip_restore_enabled and report["restore_setup_input"]["status"]!="input_sent_visual_review_required":
                raise RuntimeError("Reviewed ARM64 restore screen not acted on")
            outstanding=[name for name,step in report["reviewed_wizard_steps"].items() if step["status"]=="not_attempted"]
            if outstanding:
                raise RuntimeError("Reviewed ARM64 setup control not reached: "+outstanding[0])
            if home_enabled and home["status"]!="verified":
                raise RuntimeError("Guest Home and the Settings response were not both verified")
            # A changed screenshot can be a dialog or animation; never mark boot
            # or guest input delivery verified without independent runtime evidence.
            report["distinct_frames"]=len({f["pixel_sha256"] for f in report["frames"]})
            report["outcome"]="STATIC_DISPLAY_BOOT_UNVERIFIED" if report["distinct_frames"]<=1 else "CAPTURED_REQUIRES_VISUAL_AND_RUNTIME_REVIEW"
            print("ARM64_DISTINCT_FRAMES",report["distinct_frames"],flush=True)
            if report["distinct_frames"]<=1:
                raise RuntimeError("No changing guest framebuffer; Android boot not verified")
    except Exception as exc:
        report["error"]=str(exc)[:500]
        raise
    finally:
        if adb_daemon is not None and adb_daemon.poll() is None:
            adb_daemon.terminate()
            try:adb_daemon.wait(timeout=5)
            except subprocess.TimeoutExpired:adb_daemon.kill();adb_daemon.wait()
        proc.terminate()
        try:proc.wait(timeout=10)
        except subprocess.TimeoutExpired:proc.kill();proc.wait()
        with (out/"qemu.log").open(errors="replace") as host_graphics:
            report["host_graphics_fence_sync_failures"]=sum(
                "Failed to create fence sync object" in line for line in host_graphics
            )
        print("ARM64_HOST_GRAPHICS_FENCE_SYNC_FAILURES",report["host_graphics_fence_sync_failures"],flush=True)
        serial=out/"serial.log"
        if serial.is_file():
            serial_text=serial.read_text(errors="replace")
            report["serial_boot_diagnostics"]=summarize(serial_text)
            graphics_lines=[line for line in serial_text.splitlines() if "[drm] features:" in line or "[drm] number of cap sets:" in line]
            report["graphics_guest_observations"]=graphics_lines
            (out/"guest-graphics-features.txt").write_text("\n".join(graphics_lines)+"\n")
            print("ARM64_GRAPHICS_GUEST_OBSERVATIONS",json.dumps(graphics_lines),flush=True)
            print("ARM64_SERIAL_BOOT_DIAGNOSTICS",json.dumps(report["serial_boot_diagnostics"]),flush=True)
        report["actual_elapsed_seconds"]=round(time.monotonic()-started,2)
        p=pathlib.Path("/sys/fs/cgroup/cpu.stat")
        if p.is_file(): (out/"host-cpu.stat-final.txt").write_text(p.read_text())
        save()
