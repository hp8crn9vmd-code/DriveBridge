#!/usr/bin/env python3
"""Stage exact first-boot inputs on the disposable API37 Android emulator.

No physical device, root, permission changes, or guest setup bypass.
The native worker repeats all SHA-256 checks before invoking QEMU.
"""
import hashlib
import os
import pathlib
import re
import subprocess
import sys
import tempfile
import zipfile

app="com.headswap.desk"
profile=os.environ.get("DB_GUEST_PROFILE","baseline")
if profile not in ("baseline","diagnostic"):
    raise SystemExit("Unknown guest resource profile")
probe="guest-arm64-diagnostic" if profile=="diagnostic" else "guest-arm64-first-boot"
evidence=pathlib.Path("guest-arm64-first-boot-evidence")
evidence.mkdir(exist_ok=True)
disks=pathlib.Path(sys.argv[1]).resolve()
donor=pathlib.Path(sys.argv[2]).resolve()
expected={
    "vda.qcow2":(2230714368,"f65e2a3b878b211d6dacec4a18398cc791d8a411c9a82446c9a61f6f9c3627ef"),
    "vdb.qcow2":(196864,"de001102cbc8ff7aa8eb6c69d750cf22b94104935a0de6277ec5f24509927745"),
    "uefi-code.fd":(67108864,"87881a90c57a8526e87415d33ccdb5babef9161f7fdad1bbc277e8c7fbf54482"),
    "uefi-vars.fd":(67108864,"b3b855c5a80310168051164986855692d1bdb06e67619856177965cd87c6774f"),
}
def require(condition,message):
    if not condition:raise RuntimeError(message)
def sha(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def adb(*args,timeout=120,**kw):
    return subprocess.run(["adb",*args],check=True,timeout=timeout,**kw)
def read(*args):
    return adb(*args,capture_output=True,text=True).stdout.strip()

require(read("shell","getprop","ro.kernel.qemu")=="1","Disposable emulator required")
require(read("shell","getprop","ro.build.version.sdk")=="37","API37 host required")
require(read("shell","getenforce")=="Enforcing","SELinux enforcing required")
require(read("shell","getprop","ro.product.cpu.abi")=="x86_64","Cross-ABI disposable host required")
require(sha(donor)=="0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628",
        "Native donor hash mismatch")

def measured_host_capacity():
    """Record all CPU layers before provisioning the guest, not just its requested SMP."""
    import json
    online=read("shell","cat","/sys/devices/system/cpu/online")
    cpus=set()
    for group in online.split(","):
        match=re.fullmatch(r"([0-9]+)(?:-([0-9]+))?",group.strip())
        require(match is not None,"Unexpected outer CPU list: "+online)
        first=int(match.group(1))
        last=int(match.group(2) or first)
        require(0<=first<=last<256,"Invalid outer CPU range")
        cpus.update(range(first,last+1))
    runner_count=len(os.sched_getaffinity(0))
    minimum=4 if profile=="diagnostic" else 2
    capacity={"profile":profile,"runner_available_logical_cpus":runner_count,
              "outer_android_online_cpus":len(cpus),"outer_android_cpu_list":online,
              "requested_inner_vcpus":minimum,
              "outer_meminfo":read("shell","head","-n","3","/proc/meminfo"),
              "cpu_capacity_verified":runner_count>=minimum and len(cpus)>=minimum,
              "scope":"CPU visibility only; not dedicated physical cores or performance certification"}
    (evidence/"host-capacity.json").write_text(json.dumps(capacity,indent=2)+"\n")
    print("HOST_CPU_CAPACITY",json.dumps(capacity),flush=True)
    require(capacity["cpu_capacity_verified"],
            "Underprovisioned nested emulator: runner or outer Android has fewer online CPUs than the inner VM")
measured_host_capacity()

def collect():
    for remote,name in [
        ("files/arm64-first-boot/guest-uart.log","guest-uart.log"),
        ("cache/arm64-first-boot/worker-capacity.json","worker-capacity.json"),
        ("cache/arm64-first-boot/tcg-jit-samples.jsonl","tcg-jit-samples.jsonl"),
        ("cache/arm64-first-boot/native-stdio.log","native-stdio.log"),
        ("cache/arm64-first-boot/first-boot-error.txt","first-boot-error.txt"),
        ("cache/arm64-first-boot/native-clean-return.txt","native-clean-return.txt")]:
        with (evidence/name).open("wb") as out:
            subprocess.run(["adb","exec-out","run-as",app,"cat",remote],stdout=out,
                           stderr=subprocess.DEVNULL,timeout=60)
    # Fresh disposable guest only. Never collect a physical phone's logcat
    # or any signed-in user session. Keep bounded head/tail evidence separately.
    remote_log="cache/arm64-first-boot/guest-android-logcat.log"
    try:
        length=int(read("shell","run-as",app,"stat","-c","%s",remote_log))
        limit=8*1024*1024
        with (evidence/"guest-android-logcat.log").open("wb") as out:
            adb("exec-out","run-as",app,"head","-c",str(limit),remote_log,stdout=out,timeout=90)
        if length>limit:
            with (evidence/"guest-android-logcat-tail.log").open("wb") as out:
                adb("exec-out","run-as",app,"tail","-c",str(limit),remote_log,stdout=out,timeout=90)
        import json
        (evidence/"guest-android-logcat-capture.json").write_text(json.dumps({
            "source":"private hvc1 file backend","source_bytes":length,
            "capture_limit_per_segment":limit,"truncated":length>2*limit,
            "scope":"fresh disposable guest only; capture does not establish Android boot"
        },indent=2)+"\n")
        print("GUEST_ANDROID_LOGCAT_CAPTURE_BYTES",length,flush=True)
    except (subprocess.SubprocessError,ValueError,OSError) as error:
        print("GUEST_ANDROID_LOGCAT_CAPTURE_UNAVAILABLE",type(error).__name__,flush=True)
    try:
        names=read("shell","run-as",app,"ls","cache/arm64-first-boot/frames").splitlines()
        for name in names:
            if re.fullmatch(r"frame-[0-9]{1,2}\.png",name):
                with (evidence/name).open("wb") as out:
                    adb("exec-out","run-as",app,"cat","cache/arm64-first-boot/frames/"+name,stdout=out)
    except subprocess.SubprocessError:pass
    # Native QEMU may exit from C before Java's catch/finally or stdio flush.
    # Preserve all tags for the exact dedicated worker PID, plus Android's
    # process-exit record, rather than relying only on selected Java log tags.
    report=evidence/"instrumentation.txt"
    worker=re.search(r"^INSTRUMENTATION_RESULT: workerPid=([0-9]+)$",
                     report.read_text(errors="replace"),re.MULTILINE) if report.exists() else None
    if worker:
        with (evidence/"worker-all-logcat.txt").open("wb") as out:
            subprocess.run(["adb","logcat","-b","all","-d","-v","threadtime",
                            "--pid="+worker.group(1),"-t","4000"],stdout=out,
                           stderr=subprocess.STDOUT,timeout=60)
    # Record the final storage checkpoint, not the private disk contents.
    # The cold-reopen worker is selected only from the actual instrumentation reply.
    with (evidence/"vm-lifecycle.txt").open("wb") as out:
        subprocess.run(["adb","exec-out","run-as",app,"cat",
                        "files/arm64-first-boot/vm-lifecycle.txt"],
                       stdout=out,stderr=subprocess.DEVNULL,timeout=60)
    if report.exists():
        reply=report.read_text(errors="replace")
        resume=re.search(r"^INSTRUMENTATION_RESULT: reopenRuntimeDirectory=(arm64-resume-[0-9a-f-]{12})$",reply,re.MULTILINE)
        resume_pid=re.search(r"^INSTRUMENTATION_RESULT: reopenWorkerPid=([0-9]+)$",reply,re.MULTILINE)
        if resume:
            for name in ("native-stdio.log","first-boot-error.txt","native-clean-return.txt","worker-capacity.json"):
                with (evidence/("reopen-"+name)).open("wb") as out:
                    subprocess.run(["adb","exec-out","run-as",app,"cat",
                                    "cache/"+resume.group(1)+"/"+name],stdout=out,
                                   stderr=subprocess.DEVNULL,timeout=60)
        if resume_pid:
            with (evidence/"reopen-worker-logcat.txt").open("wb") as out:
                subprocess.run(["adb","logcat","-b","all","-d","-v","threadtime",
                                "--pid="+resume_pid.group(1),"-t","4000"],
                               stdout=out,stderr=subprocess.STDOUT,timeout=60)
    with (evidence/"app-exit-info.txt").open("wb") as out:
        subprocess.run(["adb","shell","dumpsys","activity","exit-info",app],
                       stdout=out,stderr=subprocess.STDOUT,timeout=60)
    for args,name in [(["logcat","-d","-v","threadtime","-s","GuestProcessLab","AndroidRuntime","libc","DEBUG"],"native-logcat.txt"),
                      (["logcat","-b","crash","-d","-v","threadtime"],"crash-logcat.txt")]:
        with (evidence/name).open("wb") as out:
            subprocess.run(["adb",*args],stdout=out,stderr=subprocess.DEVNULL,timeout=60)
try:
    adb("install","android/app/build/outputs/apk/debug/app-debug.apk",timeout=180)
    adb("install","android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk",timeout=180)
    with tempfile.TemporaryDirectory() as tmp:
        temp=pathlib.Path(tmp)
        import shutil
        with zipfile.ZipFile(donor) as archive:
            for member,name in [("assets/roms/QUBE_ARM_EFI.fd","uefi-code.fd"),
                                ("assets/roms/QUBE_ARM_VARS.fd","uefi-vars.fd")]:
                require(archive.getinfo(member).file_size==expected[name][0],"Invalid firmware size")
                with archive.open(member) as source,(temp/name).open("xb") as target:
                    shutil.copyfileobj(source,target,1024*1024)
        paths={name:(disks/name if name.endswith(".qcow2") else temp/name) for name in expected}
        for name,path in paths.items():
            size,digest=expected[name]
            require(path.stat().st_size==size and sha(path)==digest,"Host input mismatch: "+name)
        # A newly installed APK may not have called Context.getFilesDir() yet.
        # Initialize the parent under its own UID, but never reuse a guest root.
        uid=read("shell","run-as",app,"id","-u")
        require(uid.isdecimal() and int(uid)>=10000,"Expected application UID")
        private_root=read("shell","run-as",app,"pwd")
        require(private_root in ("/data/user/0/"+app,"/data/data/"+app),
                "Unexpected run-as working directory")
        adb("shell","run-as",app,"test","!","-L","files")
        adb("shell","run-as",app,"mkdir","-p","files")
        adb("shell","run-as",app,"test","-d","files")
        adb("shell","run-as",app,"test","!","-L","files")
        # Deliberately omit -p here: an existing VM or interrupted import must
        # not be silently overwritten or reused by a first-boot task.
        adb("shell","run-as",app,"mkdir","files/arm64-first-boot")
        adb("shell","run-as",app,"test","!","-L","files/arm64-first-boot")
        print("PRIVATE_GUEST_STORAGE_INITIALIZED",flush=True)
        for name,path in paths.items():
            # Raw stdin, not an external-storage permission or guest file share.
            remote="files/arm64-first-boot/"+name
            partial=remote+".partial"
            # Exclusive partial file creation; verify bytes before committing.
            # All file names are fixed by the pinned manifest above.
            with path.open("rb") as stream:
                adb("shell","-T",f"run-as {app} sh -c 'umask 077; set -C; cat > {partial}'",
                    stdin=stream,timeout=600)
            size=read("shell","run-as",app,"stat","-c","%s",partial)
            require(size==str(expected[name][0]),"Staged input length mismatch: "+name)
            digest=read("shell","run-as",app,"sha256sum",partial).split()
            require(bool(digest) and digest[0]==expected[name][1],
                    "Staged input hash mismatch: "+name)
            adb("shell","run-as",app,"test","!","-e",remote)
            adb("shell","run-as",app,"mv",partial,remote)
            print("PRIVATE_GUEST_INPUT_STAGED",name,size,digest[0],flush=True)
        # The native first-boot gate independently re-verifies every file.
        print("ALL_PINNED_PRIVATE_GUEST_INPUTS_VERIFIED",flush=True)
    with (evidence/"instrumentation.txt").open("wb") as log:
        adb("shell","am","instrument","-w","-r","-e","probe",probe,
            "com.headswap.desk.test/com.headswap.desk.qa.CompatibilityProbe",stdout=log,
            timeout=3600 if profile=="diagnostic" else 2400)
    report=(evidence/"instrumentation.txt").read_text(errors="replace")
    print(report,flush=True)
    require("INSTRUMENTATION_RESULT: error=" not in report,"Instrumentation error")
    expected_ram=4294967296 if profile=="diagnostic" else 2147483648
    expected_cpus=4 if profile=="diagnostic" else 2
    require(f"INSTRUMENTATION_RESULT: measuredGuestRamBytes={expected_ram}" in report
            and f"INSTRUMENTATION_RESULT: measuredGuestVcpus={expected_cpus}" in report,
            "Guest resource measurement missing or mismatched")
    require("INSTRUMENTATION_CODE: -1" in report and
            "outcome=UNIFIED_APK_ARM64_QMP_AND_FRAMEBUFFER_OBSERVED" in report and
            "guestBootVerified=false" in report and "persistentStorageVerified=false" in report,
            "Full guest observation gate not met")
    if profile=="baseline":
        require("INSTRUMENTATION_RESULT: coldDiskReopenVerified=true" in report
                and "INSTRUMENTATION_RESULT: reopenedQcowDisks=2" in report
                and "INSTRUMENTATION_RESULT: diskReopenStage=COLD_REOPEN_AND_NATIVE_RETURN_VERIFIED" in report,
                "Checkpointed disk reopen not verified")
    else:
        # Verify the bounded post-boot observation was actually performed,
        # rather than merely increasing the instrumentation timeout.
        observed=re.search(r"^INSTRUMENTATION_RESULT: bootActionObservedDuringCapture=(true|false)$",report,re.M)
        require(observed is not None,"Missing live boot-action observation result")
        jit=re.search(r"^INSTRUMENTATION_RESULT: tcgJitSamples=(\d+)$",report,re.M)
        require(jit is not None,"Missing diagnostic translation-cache measurement status")
        print("TCG_JIT_RECOGNIZED_SAMPLES",int(jit.group(1)),flush=True)
        if int(jit.group(1))==0:
            print("TCG_JIT_STATISTICS_UNAVAILABLE_NOT_A_PERFORMANCE_PASS",flush=True)
        planned=re.search(r"^INSTRUMENTATION_RESULT: plannedLastSample=(\d+)$",report,re.M)
        last=re.search(r"^INSTRUMENTATION_RESULT: lastObservedSample=(\d+)$",report,re.M)
        elapsed=re.search(r"^INSTRUMENTATION_RESULT: observationElapsedMs=(\d+)$",report,re.M)
        require(planned is not None and last is not None and elapsed is not None,
                "Missing measured observation window")
        require(70<=int(planned.group(1))<=90 and int(last.group(1))==int(planned.group(1))
                and int(elapsed.group(1))>=2100000,
                "Diagnostic observation did not meet the 35-minute minimum")
        if observed.group(1)=="true":
            samples=re.search(r"^INSTRUMENTATION_RESULT: postBootActionSamples=(\d+)$",report,re.M)
            first=re.search(r"^INSTRUMENTATION_RESULT: firstBootActionSample=(\d+)$",report,re.M)
            complete=re.search(r"^INSTRUMENTATION_RESULT: postBootWindowComplete=(true|false)$",report,re.M)
            require(samples is not None and first is not None and complete is not None
                    and int(samples.group(1))==int(last.group(1))-int(first.group(1))
                    and (complete.group(1)=="true")== (int(samples.group(1))>=20),
                    "Post-boot observation accounting mismatch")
            # A late action close to the absolute ceiling is partial evidence,
            # not a successful full post-boot or stable-boot verification.
            if complete.group(1)=="false":
                require(int(last.group(1))==90,"Premature post-boot cutoff")
                print("POST_BOOT_WINDOW_INCOMPLETE_AT_ABSOLUTE_CEILING",flush=True)
        require("INSTRUMENTATION_RESULT: diskReopenStage=NOT_APPLICABLE_DIAGNOSTIC_FRESH_BOOT" in report,
                "Diagnostic profile must not reuse baseline checkpoint")
finally:
    collect()
    # Independently classify guest framework restarts even when the native
    # loop completes successfully. This report does not certify guest boot.
    serial=evidence/"guest-uart.log"
    if serial.is_file():
        import json
        from summarize_arm64_serial import summarize
        report=summarize(serial.read_text(errors="replace"))
        (evidence/"framework-summary.json").write_text(json.dumps(report,indent=2)+"\n")
        print("GUEST_FRAMEWORK_STATE",report["framework_state"],
              "restarts",len(report["confirmed_framework_restarts"]),flush=True)
