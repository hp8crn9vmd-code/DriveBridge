#!/usr/bin/env python3
"""Run a complete, interactive Android 17 ARM64 LAB guest lifecycle on Linux.

Example:
  python3 tools/qube-lab/run-guest-lifecycle.py \
    --archive /path/to/pinned-utm.zip --work /path/to/new-lab-directory \
    --apk-dir /path/to/published-apks --fingerprint independently-pinned-fingerprint \
    --apksigner /path/to/apksigner --disposable-lab

The operator must complete the normal guest setup and authorize ADB in the
guest if it is available. No setup bypass, root, key injection, external
network, physical phone target, or account login. The working disks remain
in --work after completion or failure; never overwrite an existing VM.
"""
import argparse
import hashlib
import importlib.util
import json
import os
import pathlib
import platform
import shutil
import socket
import subprocess
import sys
import time

HERE = pathlib.Path(__file__).resolve().parent

def require(ok, message):
    if not ok:
        raise RuntimeError(message)

def sha(path):
    with path.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()

def load(name, filename):
    spec = importlib.util.spec_from_file_location(name, HERE / filename)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

runtime = load("guest_runtime", "verify-guest-runtime.py")

class QMP:
    def __init__(self, path, proc):
        deadline = time.monotonic() + 30
        while not path.is_socket():
            require(proc.poll() is None, "VM exited before QMP")
            require(time.monotonic() < deadline, "QMP socket timeout")
            time.sleep(.1)
        self.sock = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
        self.sock.settimeout(15)
        self.sock.connect(str(path))
        self.stream = self.sock.makefile("rwb")
        self.events = []
        self.seq = 0
        require("QMP" in self.receive(), "Invalid QMP greeting")
        self.call("qmp_capabilities")

    def receive(self):
        line = self.stream.readline()
        require(bool(line), "QMP disconnected")
        return json.loads(line)

    def call(self, command, arguments=None):
        self.seq += 1
        req = {"execute": command, "id": self.seq}
        if arguments is not None:
            req["arguments"] = arguments
        self.stream.write((json.dumps(req)+"\n").encode())
        self.stream.flush()
        while True:
            msg = self.receive()
            if "event" in msg:
                self.events.append(msg)
                continue
            if msg.get("id") != self.seq:
                continue
            require("error" not in msg, "QMP: "+str(msg.get("error")))
            return msg["return"]

    def close(self):
        self.stream.close()
        self.sock.close()

class Lifecycle:
    def __init__(self, args):
        self.a = args
        self.work = args.work.resolve()
        self.out = self.work / "evidence"
        self.disks = self.work / "disks"
        self.env = os.environ.copy()
        self.proc = None
        self.daemon = None
        self.qmp = None
        self.generation = 0
        self.endpoint = f"127.0.0.1:{args.guest_port}"
        self.report = {"scope":"Linux ARM64 guest lab; not Android phone-host integration",
                       "phase":"preflight","generations":[],
                       "app_runtime_verified":False,"cold_boot_verified":False,
                       "persistent_storage_verified":False,"app_private_data_verified":False,
                       "stable_release_verified":False}
        self.work.mkdir(parents=True, exist_ok=False)
        self.out.mkdir()
        self.save()

    def save(self):
        tmp = self.out / "lifecycle.json.tmp"
        tmp.write_text(json.dumps(self.report,indent=2)+"\n")
        tmp.replace(self.out/"lifecycle.json")

    def log_phase(self, phase):
        self.report["phase"] = phase
        self.save()
        print(phase, flush=True)

    def run(self, *args, timeout=60):
        return subprocess.run(args,env=self.env,capture_output=True,text=True,
                              check=True,timeout=timeout).stdout.strip()

    def adb(self, *args, timeout=30):
        return self.run("adb","-s",self.endpoint,*args,timeout=timeout)

    def shell(self,*args):
        return self.adb("shell",*args)

    def prepare(self):
        a = self.a
        require(a.disposable_lab, "Explicit disposable lab opt-in required")
        require(platform.system()=="Linux" and os.environ.get("DISPLAY"),
                "Interactive Linux display required")
        require(a.fingerprint.strip() and a.fingerprint == a.fingerprint.strip(),
                "Independently pinned fingerprint required")
        require(a.guest_port != a.adb_port and all(1024 <= p <= 65535 for p in
                    (a.guest_port,a.adb_port)), "Invalid isolated ports")
        for command in ("qemu-system-aarch64","qemu-img","adb","ss"):
            require(shutil.which(command), "Missing "+command)
        for port in (a.guest_port,a.adb_port):
            with socket.socket(socket.AF_INET,socket.SOCK_STREAM) as check:
                check.bind(("127.0.0.1",port))
        # Preflight both exact artifacts before starting a guest.
        for package,digest,name in runtime.APKS:
            apk = a.apk_dir.resolve()/name
            require(sha(apk)==digest,"Published APK digest mismatch: "+name)
            info = self.run(a.apksigner,"verify","--verbose","--print-certs",str(apk))
            (self.out/(name+".signature.txt")).write_text(info+"\n")
        require(a.firmware_code.is_file() and a.firmware_vars.is_file(),"Missing matching AAVMF firmware")
        require(a.firmware_code.stat().st_size==a.firmware_vars.stat().st_size==64*1024*1024,
                "Expected matching 64 MiB AAVMF layout")
        self.code = self.work/"AAVMF_CODE.fd"
        self.vars = self.work/"AAVMF_VARS.fd"
        shutil.copyfile(a.firmware_code,self.code)
        shutil.copyfile(a.firmware_vars,self.vars)
        self.code.chmod(0o444)
        subprocess.run([sys.executable,str(HERE/"prepare-arm64-guest.py"),
                        str(a.archive.resolve()),str(self.disks),str(self.out)],
                       check=True,timeout=900)
        self.report["firmware_code_sha256"] = sha(self.code)
        self.report["initial_vars_sha256"] = sha(self.vars)
        # Record inode identity so a cold restart cannot silently substitute a disk.
        self.disk_identity = {name:(self.disks/name).stat().st_ino
                              for name in ("vda.qcow2","vdb.qcow2")}
        self.report["disk_identity"] = self.disk_identity
        self.log_phase("PINNED_INPUTS_PREPARED")

    def start_adb(self):
        home = self.work/"adb-home"
        home.mkdir()
        for key in ("ADB_SERVER_SOCKET","ANDROID_ADB_SERVER_PORT","ANDROID_SERIAL",
                    "ADB_VENDOR_KEYS","ANDROID_USER_HOME","ANDROID_SDK_HOME"):
            self.env.pop(key,None)
        self.env["HOME"]=str(home)
        self.env["ADB_SERVER_SOCKET"]=f"tcp:127.0.0.1:{self.a.adb_port}"
        server_env=self.env.copy()
        server_env.pop("ADB_SERVER_SOCKET")
        with (self.out/"adb-server.log").open("wb") as log:
            self.daemon=subprocess.Popen(["adb","-L",f"tcp:127.0.0.1:{self.a.adb_port}",
                                          "server","nodaemon"],env=server_env,
                                          stdout=log,stderr=subprocess.STDOUT)
        deadline=time.monotonic()+20
        while time.monotonic()<deadline:
            require(self.daemon.poll() is None,"Isolated ADB daemon exited")
            try:
                with socket.create_connection(("127.0.0.1",self.a.adb_port),timeout=1):
                    pass
                listeners=self.run("ss","-H","-ltn",f"sport = :{self.a.adb_port}")
                addresses=[line.split()[3] for line in listeners.splitlines() if line.strip()]
                require(addresses and all(x in (f"127.0.0.1:{self.a.adb_port}",
                                               f"[::1]:{self.a.adb_port}") for x in addresses),
                        "ADB server not confined to loopback")
                require("List of devices attached" in self.run("adb","devices"),"ADB unavailable")
                self.log_phase("ISOLATED_ADB_READY")
                return
            except OSError:
                time.sleep(.5)
        raise RuntimeError("ADB daemon timeout")

    def command(self,sockpath):
        # Match the reviewed Linux guest configuration. Native KVM is opt-in
        # and never assumed merely because a /dev/kvm node exists.
        a=self.a
        memory,cpu_count=a.memory,a.cpus
        accel="tcg,tb-size=1024,thread=multi"
        cpu="cortex-a76"
        if a.kvm:
            require(platform.machine() in ("aarch64","arm64") and
                    os.access("/dev/kvm",os.R_OK|os.W_OK),"KVM unavailable on native ARM64")
            accel,cpu="kvm","host"
        gpu,display=("virtio-gpu-gl-pci","sdl,gl=on") if a.virgl else ("virtio-gpu-pci","sdl,gl=off")
        if a.virgl:
            self.env["LIBGL_ALWAYS_SOFTWARE"]="1"
        return ["qemu-system-aarch64","-machine","virt,gic-version=3,highmem="+
                ("on" if memory>3072 else "off"),"-cpu",cpu,"-accel",accel,
                "-smp",str(cpu_count),"-m",str(memory),"-name","DriveBridge Android 17 LAB",
                "-device",gpu,"-display",display,"-device","qemu-xhci,id=usb-bus",
                "-device","usb-tablet,bus=usb-bus.0","-device","usb-kbd,bus=usb-bus.0",
                "-device","virtio-serial","-device","virtio-rng-pci",
                "-device","virtio-net-pci,netdev=isolated,romfile=",
                "-netdev",f"user,id=isolated,restrict=on,hostfwd=tcp:127.0.0.1:{a.guest_port}-:5555",
                "-drive",f"if=pflash,unit=0,format=raw,readonly=on,file={self.code}",
                "-drive",f"if=pflash,unit=1,format=raw,file={self.vars}",
                "-device","virtio-blk-pci,drive=vda,bootindex=0",
                "-device","virtio-blk-pci,drive=vdb,bootindex=1",
                "-drive",f"file={self.disks/'vda.qcow2'},format=qcow2,if=none,id=vda",
                "-drive",f"file={self.disks/'vdb.qcow2'},format=qcow2,if=none,id=vdb",
                "-qmp",f"unix:{sockpath},server=on,wait=off",
                "-serial",f"file:{self.out/f'serial-{self.generation}.log'}",
                "-monitor","none","-no-reboot","-no-shutdown"]

    def boot(self):
        require(self.proc is None or self.proc.poll() is not None,"Previous VM still running")
        for name,inode in self.disk_identity.items():
            require((self.disks/name).stat().st_ino==inode,"Working disk replaced: "+name)
        self.generation+=1
        sockpath=self.work/f"vm-{self.generation}.sock"
        require(not sockpath.exists() and len(os.fsencode(sockpath))<100,"QMP socket path invalid")
        cmd=self.command(sockpath)
        with (self.out/f"qemu-{self.generation}.log").open("wb") as log:
            self.proc=subprocess.Popen(cmd,env=self.env,stdout=log,stderr=subprocess.STDOUT)
        self.qmp=QMP(sockpath,self.proc)
        self.report["generations"].append({"generation":self.generation,"pid":self.proc.pid,
                    "command":cmd,"initial_status":self.qmp.call("query-status")})
        self.log_phase(f"VM_{self.generation}_STARTED")
        print("Complete ordinary guest setup and authorize the isolated ADB key if prompted. "
              "Do not sign into an account. The guest has no unrestricted network.",flush=True)

    def ready(self):
        deadline=time.monotonic()+self.a.boot_timeout
        while time.monotonic()<deadline:
            require(self.proc.poll() is None,"Guest process exited")
            status=self.qmp.call("query-status")
            require(status.get("status") not in ("shutdown","internal-error","guest-panicked"),
                    "Guest not running: "+str(status))
            try:
                self.run("adb","connect",self.endpoint,timeout=8)
                if self.adb("get-state",timeout=5)=="device":
                    observed=runtime.read_guest(self.shell)
                    self.report["last_observed_guest"]=observed
                    self.save()
                    # Wrong identity is terminal; incomplete setup can progress normally.
                    if observed["fingerprint"]:
                        require(observed["fingerprint"]==self.a.fingerprint,"Guest fingerprint mismatch")
                    if observed["boot"]=="1" and observed["setup"]=="1" and observed["provisioned"]=="1":
                        runtime.validate_guest(observed,self.a.fingerprint,"arm64-v8a")
                        self.log_phase(f"VM_{self.generation}_AUTHORIZED_AND_READY")
                        return
            except (subprocess.SubprocessError,OSError):
                pass
            time.sleep(5)
        raise RuntimeError("Authorized guest setup/runtime not reached within timeout")

    def gate(self,script,phase,out,extra=()):
        cmd=[sys.executable,str(HERE/script),"--serial",self.endpoint,"--fingerprint",
             self.a.fingerprint,"--abi","arm64-v8a","--out",str(out),*extra]
        subprocess.run(cmd,env=self.env,check=True,timeout=900)
        result=json.loads((out/"report.json").read_text())
        require(not result.get("error"),phase+" reported failure")
        return result

    def shutdown(self):
        # Use the ordinary Android power-off UI. A new boot ID is not enough:
        # require a guest-initiated QMP SHUTDOWN event and clean QEMU exit.
        print("Use Android's normal Power off action now (not the host window close button).",flush=True)
        deadline=time.monotonic()+self.a.shutdown_timeout
        while time.monotonic()<deadline:
            require(self.proc.poll() is None,"VM exited without confirmed guest shutdown")
            status=self.qmp.call("query-status")
            events=[e for e in self.qmp.events if e.get("event")=="SHUTDOWN" and
                    e.get("data",{}).get("guest") is True and
                    e.get("data",{}).get("reason")=="guest-shutdown"]
            if status.get("status")=="shutdown" and events:
                self.report["generations"][-1]["guest_shutdown"]=events[-1]
                self.save()
                self.qmp.call("quit")
                self.qmp.close()
                self.qmp=None
                self.proc.wait(timeout=20)
                require(self.proc.returncode==0,"QEMU did not exit cleanly")
                self.report["generations"][-1]["exit_code"]=self.proc.returncode
                self.log_phase(f"VM_{self.generation}_CLEAN_SHUTDOWN")
                try:self.run("adb","disconnect",self.endpoint,timeout=5)
                except subprocess.SubprocessError:pass
                return
            time.sleep(2)
        raise RuntimeError("Normal guest power-off not confirmed")

    def run_all(self):
        self.prepare()
        self.start_adb()
        self.boot()
        self.ready()
        result=self.gate("verify-guest-runtime.py","Runtime",self.out/"runtime",
                         ("--apk-dir",str(self.a.apk_dir.resolve()),"--apksigner",self.a.apksigner))
        require(all(result.get(k) is True for k in ("boot_verified","desktop_verified","apps_verified")),
                "Incomplete app runtime gate")
        self.report["app_runtime_verified"]=True
        self.log_phase("BOTH_APPS_FOREGROUND_VERIFIED")
        prepared=self.gate("verify-guest-persistence.py","Persistence prepare",self.out/"before",
                           ("--phase","prepare"))
        require(prepared.get("phase")=="prepared","Persistence marker not prepared")
        self.shutdown()
        self.boot()
        self.ready()
        verified=self.gate("verify-guest-persistence.py","Persistence verify",self.out/"after",
                           ("--phase","verify","--before",str(self.out/"before/report.json")))
        require(verified.get("persistent_storage_verified") is True and verified.get("marker_cleanup") is True,
                "Persistence verification incomplete")
        self.report["persistent_storage_verified"]=True
        self.report["cold_boot_verified"]=True
        # Relaunch both apps after cold boot, without reinstalling.
        for package,_,_ in runtime.APKS:
            component=runtime.component_from(self.shell("cmd","package","resolve-activity",
                      "--brief","-a","android.intent.action.MAIN","-c",
                      "android.intent.category.LAUNCHER",package),package)
            start=self.shell("am","start","-W","-n",component)
            require(any(line.strip()=="Status: ok" for line in start.splitlines()),"Post-restart launch failed: "+package)
            for _ in range(15):
                if runtime.foreground_activity(self.shell("dumpsys","activity","activities"), package):
                    break
                time.sleep(2)
            else:raise RuntimeError("Post-restart foreground missing: "+package)
            png=subprocess.check_output(["adb","-s",self.endpoint,"exec-out","screencap","-p"],
                                        env=self.env,timeout=30)
            require(png.startswith(b"\x89PNG\r\n\x1a\n"),"Missing post-restart screenshot")
            (self.out/(package+"-after-restart.png")).write_bytes(png)
        self.log_phase("BOTH_APPS_RELAUNCHED_AFTER_COLD_BOOT")
        self.shutdown()
        self.log_phase("LINUX_LAB_LIFECYCLE_COMPLETE")
        # No claim of private app state, phone host, Gemini, car display or production stability.

    def cleanup(self):
        if self.qmp:
            try:self.qmp.close()
            except OSError:pass
        for proc in (self.proc,self.daemon):
            if proc is not None and proc.poll() is None:
                proc.terminate()
                try:proc.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    proc.kill()
                    proc.wait()
        self.save()

def main():
    p=argparse.ArgumentParser(description=__doc__)
    for key in ("archive","work","apk-dir"):
        p.add_argument("--"+key,type=pathlib.Path,required=True)
    p.add_argument("--fingerprint",required=True)
    p.add_argument("--apksigner",default="apksigner")
    p.add_argument("--firmware-code",type=pathlib.Path,default=pathlib.Path("/usr/share/AAVMF/AAVMF_CODE.fd"))
    p.add_argument("--firmware-vars",type=pathlib.Path,default=pathlib.Path("/usr/share/AAVMF/AAVMF_VARS.fd"))
    p.add_argument("--guest-port",type=int,default=15555)
    p.add_argument("--adb-port",type=int,default=15038)
    p.add_argument("--memory",type=int,choices=(2048,6144),default=6144)
    p.add_argument("--cpus",type=int,choices=(2,4),default=4)
    p.add_argument("--boot-timeout",type=int,default=2700)
    p.add_argument("--shutdown-timeout",type=int,default=300)
    p.add_argument("--virgl",action="store_true")
    p.add_argument("--kvm",action="store_true")
    p.add_argument("--disposable-lab",action="store_true",required=True)
    a=p.parse_args()
    require(60<=a.boot_timeout<=3600 and 30<=a.shutdown_timeout<=900,"Invalid lifecycle timeout")
    lab=Lifecycle(a)
    try:
        lab.run_all()
    except BaseException as exc:
        lab.report["error"]=str(exc)[:1000]
        lab.log_phase("FAILED_OR_INCOMPLETE")
        raise
    finally:
        lab.cleanup()

if __name__=="__main__":
    main()
