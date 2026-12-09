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

iso=pathlib.Path(sys.argv[1]).resolve()
out=pathlib.Path("android17-evidence").resolve()
writable=os.environ.get("DB_X86_WRITABLE_LAB")=="1"
if writable:
    if not iso.is_file() or iso.suffix!=".img" or iso.stat().st_size!=8*1024**3:
        raise RuntimeError("Expected prepared 8 GiB regular LAB image")
    if iso.parent!=pathlib.Path(os.environ["RUNNER_TEMP"]).resolve():
        raise RuntimeError("Writable media must be disposable runner-local image")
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
     * (["-drive",f"if=none,id=dbpersist,format=raw,file={iso},cache=writeback",
         "-device","usb-storage,drive=dbpersist,bootindex=1"] if writable else
        ["-drive",f"file={iso},media=cdrom,readonly=on","-boot","d"]),
     "-qmp",f"unix:{sock},server=on,wait=off","-serial",f"file:{out/'serial.log'}",
     "-monitor","none","-no-reboot"]
report={"scope":"Linux x86_64 KVM guest baseline only; not nested Android host or ARM64 proof",
        "guest_claim":"Android 17 by upstream; runtime SDK not yet independently verified",
        "memory_mib":6144,"vcpus":4,"network":"none","frames":[],"boot_verified":False,
        "boot_media":"verified-writable-usb" if writable else "immutable-readonly-iso",
        "persistence_verified":False,"production_eligible":False}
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
            power_events=[]
            def record_power_event(message):
                if message.get("event") in ("POWERDOWN", "SHUTDOWN", "RESET", "GUEST_PANICKED"):
                    power_events.append(message)

            def receive():
                line=stream.readline()
                if not line: raise EOFError("QMP closed")
                message=json.loads(line)
                record_power_event(message)
                return message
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
            report["input_test"]={"status":"not_attempted"}
            report["language_test"]={"status":"not_attempted"}
            report["offline_test"]={"status":"not_attempted"}
            report["datetime_test"]={"status":"not_attempted"}
            report["restore_test"]={"status":"not_attempted"}
            report["location_test"]={"status":"not_attempted"}
            report["features_test"]={"status":"not_attempted"}
            report["protect_test"]={"status":"not_attempted"}
            report["lock_confirmation_test"]={"status":"not_attempted"}
            report["theme_test"]={"status":"not_attempted"}
            report["finish_setup_test"]={"status":"not_attempted"}
            report["home_gesture_test"]={"status":"not_attempted"}
            report["desktop_settings_test"]={"status":"not_attempted","desktop_match":False}
            # A virgl/GL guest may temporarily have no QMP display surface.
            # Continue VM execution and capture the actual SDL window instead.
            for i in range(13):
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
                        # Use full X display and move the actual QEMU window
                        # to the origin to prevent clipping of the guest UI.
                        windows=subprocess.run(["xdotool","search","--onlyvisible","--name","QEMU|DriveBridge Android 17 LAB"],
                                               capture_output=True,text=True,timeout=5).stdout.split()
                        if len(windows)==1:
                            subprocess.run(["xdotool","windowmove",windows[0],"0","0"],check=False,timeout=5)
                            geometry=subprocess.run(["xwininfo","-id",windows[0]],capture_output=True,text=True,timeout=5).stdout
                            (out/"window-geometry.txt").write_text(geometry)
                        img=ImageGrab.grab(xdisplay=os.environ["DISPLAY"])
                        img.save(png)
                        method="xvfb_full_display"
                    except (RuntimeError,OSError,KeyError) as fallback:
                        report["capture_errors"].append({"elapsed_seconds":i*30,"xvfb":str(fallback)[:500]})
                        print("CAPTURE_UNAVAILABLE_VM_CONTINUES",i,flush=True)
                        save()
                        continue
                finally:
                    ppm.unlink(missing_ok=True)
                with Image.open(png) as img:
                    report["frames"].append({"file":png.name,"width":img.width,"height":img.height,"elapsed_seconds":i*30,"method":method})
                print("ACTUAL_GUEST_FRAME",i,method,flush=True)
                save()
                # Match two exact stable pixel regions from the independently
                # reviewed 1280x720 welcome screen in artifact 16247729960.
                # Never send input to an unknown screen or another window.
                if report["input_test"]["status"]=="not_attempted" and method=="xvfb_full_display":
                    geom=(out/"window-geometry.txt")
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and
                        len(windows)==1 and "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        with Image.open(png) as im:
                            window=im.convert("RGB").crop((0,0,1280,720))
                        button=hashlib.sha256(window.crop((1035,600,1225,695)).tobytes()).hexdigest()
                        title=hashlib.sha256(window.crop((45,635,665,689)).tobytes()).hexdigest()
                        report["input_test"]["last_candidate"]={"button_sha256":button,"title_sha256":title,"frame":i}
                        save()
                        # Both pairs are independently reviewed welcome screens; never mix pairs.
                        if (button,title) in {
                            ("c14866f3ff88aa801e360b3a8325c02e6bf24730f862f53d8c8892cc9952acaf","76bb1430b416710993efa658cb085d251941550a68c09eba6b588433f6a6f8c0"),
                            ("7062c2a2369413e6436b713c80f8e4577bfe2cc15fdca689afc6ee9e3ee92a56","b0ffbfdb5a97be516c301366f30fa9a790250f08eecf3d5000b488ff6af12d7e"),
                            # Same reviewed welcome screen, three matching captures from artifact 16268328869.
                            ("1ae3b0e72877951452c2be3ad2490c56125a99f432b9fb39d7b9ae92ba8070b0","b0ffbfdb5a97be516c301366f30fa9a790250f08eecf3d5000b488ff6af12d7e"),
                            # Eleven independently inspected frames from artifact 16251675054.
                            ("ed4d21ab195abb3f42ae5a863bacd4d16d1c17243e9a96fcac202807294dfc36","76bb1430b416710993efa658cb085d251941550a68c09eba6b588433f6a6f8c0"),
                        }:
                            window.save(out/"before-start.png")
                            report["input_test"]={"status":"welcome_matched","frame":i}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"1132","648","click","1"],check=True,timeout=5)
                            report["input_test"]["status"]="start_click_sent"
                            print("GUEST_WELCOME_START_CLICK_SENT",flush=True)
                            save()
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                observed.save(out/f"after-start-{seconds}s.png")
                                report["input_test"].setdefault("frame_changes",[]).append({"wait_seconds":seconds,"welcome_regions_changed":(hashlib.sha256(observed.crop((1035,600,1225,695)).tobytes()).hexdigest(),hashlib.sha256(observed.crop((45,635,665,689)).tobytes()).hexdigest())!=(button,title)})
                                report["input_test"].setdefault("after_frames",[]).append(f"after-start-{seconds}s.png")
                                save()
                            report["input_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_INPUT_EVIDENCE_CAPTURED",flush=True)
                            save()
                # Independently reviewed stable Language page and English (United States)
                # row from artifact 16253355363. Require both regions and the actual
                # unique QEMU window geometry before issuing one click.
                if (report["input_test"]["status"]=="input_sent_visual_review_required" and
                    report["language_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def language_hashes(im):
                            return (hashlib.sha256(im.crop((45,100,310,180)).tobytes()).hexdigest(),
                                    hashlib.sha256(im.crop((670,110,1220,180)).tobytes()).hexdigest())
                        candidate=language_hashes(current)
                        report["language_test"]["last_candidate"]=list(candidate)
                        if candidate==("dce54259c1e29a1b59c6a013f597af26e0281ba7d6a962b18c5c8f894caf26ac",
                                       "2a1929039e071d85b3c95e2dc380cdc2c5d78009fe220969c1ed6bf35ee24360"):
                            current.save(out/"before-language.png")
                            report["language_test"]={"status":"language_matched","frame":i,"selection":"English (United States)","after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"850","145","click","1"],check=True,timeout=5)
                            report["language_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_ENGLISH_LANGUAGE_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-language-{seconds}s.png"
                                observed.save(out/filename)
                                report["language_test"]["after_frames"].append({"file":filename,"language_regions_changed":language_hashes(observed)!=candidate})
                                save()
                        save()
                # Offline Internet page independently inspected in artifact 16254490122.
                # Select only the visible Skip button after matching both regions.
                if (report["language_test"]["status"]=="input_sent_visual_review_required" and
                    report["offline_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def offline_hashes(im):
                            return (hashlib.sha256(im.crop((42,119,210,172)).tobytes()).hexdigest(),
                                    hashlib.sha256(im.crop((665,650,955,719)).tobytes()).hexdigest())
                        candidate=offline_hashes(current)
                        report["offline_test"]["last_candidate"]=list(candidate)
                        if candidate==("b705e2ec787146064685570a45b0560cfba5afc8a44ab0085f677b548e4a768f",
                                       "3cb9f945424f212be932f76b7c504b1eeefe18e89ee19c8f6791844ebd717b23") or candidate==("b705e2ec787146064685570a45b0560cfba5afc8a44ab0085f677b548e4a768f",
                                       "7261024714f9b35ac98feeec2b9b764c059e06e9ea8bca62aa00f7ebb7daf08e"):
                            current.save(out/"before-offline-skip.png")
                            report["offline_test"]={"status":"internet_page_matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"812",("660" if candidate[1]=="7261024714f9b35ac98feeec2b9b764c059e06e9ea8bca62aa00f7ebb7daf08e" else "684"),"click","1"],check=True,timeout=5)
                            report["offline_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_OFFLINE_SKIP_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-offline-skip-{seconds}s.png"
                                observed.save(out/filename)
                                report["offline_test"]["after_frames"].append({"file":filename,"internet_regions_changed":offline_hashes(observed)!=candidate})
                                save()
                        save()
                # Date & time page verified visually in artifact 16254558178.
                # Stable title/button regions exclude changing time/date values.
                if (report["offline_test"]["status"]=="input_sent_visual_review_required" and
                    report["datetime_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def datetime_hashes(im):
                            return (hashlib.sha256(im.crop((42,119,240,172)).tobytes()).hexdigest(),
                                    hashlib.sha256(im.crop((665,650,1260,719)).tobytes()).hexdigest())
                        candidate=datetime_hashes(current)
                        report["datetime_test"]["last_candidate"]=list(candidate)
                        # The compact Next button variant was independently inspected
                        # in artifact 16270824566 (after-offline-skip-20s and guest-12).
                        variants={
                            ("7d7d2d4022406373730523d21414ad927e031e0c8e3fb71052c2f704d50cca15",
                             "5264b2804db2d7b845f5d5199b0a4728ca51845bf7276a5243067817a1701532"):"684",
                            ("7d7d2d4022406373730523d21414ad927e031e0c8e3fb71052c2f704d50cca15",
                             "25d5c41a921bc8f1d8a97f5a7044787c51a110fca89e25d038f855aeae539477"):"660",
                        }
                        if candidate in variants:
                            current.save(out/"before-datetime.png")
                            report["datetime_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"954",variants[candidate],"click","1"],check=True,timeout=5)
                            report["datetime_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_DATETIME_NEXT_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-datetime-{seconds}s.png"
                                observed.save(out/filename)
                                report["datetime_test"]["after_frames"].append({"file":filename,"regions_changed":datetime_hashes(observed)!=candidate})
                                save()
                        save()
                # Fresh lab guest: do not import any personal backups. The
                # Restore apps and data page was reviewed in artifact 16255369503.
                if (report["datetime_test"]["status"]=="input_sent_visual_review_required" and
                    report["restore_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def restore_hashes(im):
                            return (hashlib.sha256(im.crop((42,119,445,172)).tobytes()).hexdigest(),
                                    hashlib.sha256(im.crop((665,650,955,719)).tobytes()).hexdigest())
                        candidate=restore_hashes(current)
                        report["restore_test"]["last_candidate"]=list(candidate)
                        # Compact Skip variant verified against five actual
                        # captures in writable-media artifact 16277245249.
                        variants={
                            ("0bf8f67d7ace8786a247e34a253e5b55a7fe57cb83470a2b96dfff20845046c5",
                             "3cb9f945424f212be932f76b7c504b1eeefe18e89ee19c8f6791844ebd717b23"):"684",
                            ("0bf8f67d7ace8786a247e34a253e5b55a7fe57cb83470a2b96dfff20845046c5",
                             "7261024714f9b35ac98feeec2b9b764c059e06e9ea8bca62aa00f7ebb7daf08e"):"660",
                        }
                        if candidate in variants:
                            current.save(out/"before-restore-skip.png")
                            report["restore_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"812",variants[candidate],"click","1"],check=True,timeout=5)
                            report["restore_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_RESTORE_SKIP_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-restore-skip-{seconds}s.png"
                                observed.save(out/filename)
                                report["restore_test"]["after_frames"].append({"file":filename,"regions_changed":restore_hashes(observed)!=candidate})
                                save()
                        save()
                # Location services page independently reviewed in artifact 16257896080.
                # This is a disposable network-isolated guest, with no user account.
                # Preserve existing toggle selections; advance only via the visible Next button.
                if (report["restore_test"]["status"]=="input_sent_visual_review_required" and
                    report["location_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def location_hashes(im):
                            return (hashlib.sha256(im.crop((42,119,360,172)).tobytes()).hexdigest(),
                                    hashlib.sha256(im.crop((665,650,1260,719)).tobytes()).hexdigest())
                        candidate=location_hashes(current)
                        report["location_test"]["last_candidate"]=list(candidate)
                        # Compact Next verified in artifact 16277992754,
                        # after-restore-skip-20s and guest-12 actual captures.
                        variants={
                            ("115c4d41a573cfaf95f054801ef214dd781e38f59609078fc6157769acab0598",
                             "5264b2804db2d7b845f5d5199b0a4728ca51845bf7276a5243067817a1701532"):"684",
                            ("115c4d41a573cfaf95f054801ef214dd781e38f59609078fc6157769acab0598",
                             "25d5c41a921bc8f1d8a97f5a7044787c51a110fca89e25d038f855aeae539477"):"660",
                        }
                        if candidate in variants:
                            current.save(out/"before-location.png")
                            report["location_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"954",variants[candidate],"click","1"],check=True,timeout=5)
                            report["location_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_LOCATION_NEXT_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-location-{seconds}s.png"
                                observed.save(out/filename)
                                report["location_test"]["after_frames"].append({"file":filename,"regions_changed":location_hashes(observed)!=candidate})
                                save()
                        save()
                # Exact screenshot fingerprints from after-location-20s.png.
                # The writable run in artifact 16280881052 uses the compact footer.
                if (report["location_test"]["status"]=="input_sent_visual_review_required" and
                    report["features_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def shot():
                            return ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def features_hashes(im):
                            return (hashlib.sha256(im.crop((42,119,360,172)).tobytes()).hexdigest(),
                                    hashlib.sha256(im.crop((665,650,1260,719)).tobytes()).hexdigest())
                        current=shot()
                        candidate=features_hashes(current)
                        option=hashlib.sha256(current.crop((665,100,1260,300)).tobytes()).hexdigest()
                        report["features_test"]["last_candidate"]=list(candidate)+[option]
                        next_by_footer={
                            "5264b2804db2d7b845f5d5199b0a4728ca51845bf7276a5243067817a1701532":"684",
                            "25d5c41a921bc8f1d8a97f5a7044787c51a110fca89e25d038f855aeae539477":"660",
                        }
                        next_y=next_by_footer.get(candidate[1])
                        if (candidate[0]=="18bc098ee06db114bea87defcde05dcbda0664f2f3d8e24e80669c3144196f2c" and
                            next_y is not None and option=="ce0a0d80065cdeb64ec0489d62cfe52c7446cb20908f7961716dfe459a5117ba"):
                            current.save(out/"before-features.png")
                            report["features_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            # Opt out of optional diagnostic uploads in this account-free LAB.
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"1190","180","click","1"],check=True,timeout=5)
                            time.sleep(2)
                            changed=shot()
                            changed.save(out/"features-after-opt-out.png")
                            new_option=hashlib.sha256(changed.crop((665,100,1260,300)).tobytes()).hexdigest()
                            report["features_test"]["toggle_region_changed"]=new_option!=option
                            if features_hashes(changed)!=candidate or new_option==option:
                                raise RuntimeError("Unexpected features page state after diagnostic opt-out input")
                            print("GUEST_DIAGNOSTICS_OPT_OUT_INPUT_SENT_REVIEW_REQUIRED",flush=True)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"954",next_y,"click","1"],check=True,timeout=5)
                            report["features_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_FEATURES_NEXT_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=shot()
                                filename=f"after-features-{seconds}s.png"
                                observed.save(out/filename)
                                report["features_test"]["after_frames"].append({"file":filename,"regions_changed":features_hashes(observed)!=candidate})
                                save()
                        save()
                # Fresh, disposable, network-isolated guest, no accounts or existing lock.
                # Normal Setup Wizard "Not now" choice only; never bypass an existing lock.
                # Screen reviewed in artifact 16262845854, after-features-20s.png.
                if (report["features_test"]["status"]=="input_sent_visual_review_required" and
                    report["protect_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geom=out/"window-geometry.txt"
                    geometry=geom.read_text() if geom.exists() else ""
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def protect_shot():
                            return ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        def protect_hashes(im):
                            return tuple(hashlib.sha256(im.crop(rect).tobytes()).hexdigest() for rect in
                                         ((42,100,400,151),(678,284,1232,338),(678,116,1232,283)))
                        current=protect_shot()
                        candidate=protect_hashes(current)
                        report["protect_test"]["last_candidate"]=list(candidate)
                        if candidate==("f7dde7b6d650498839a620f3011944f628a69000f51bb1992739cb3bcace87a8",
                                       "20caa4f771126f14d6df325047dd7f41a9072f6520d7530c600a6f27f362baf4",
                                       "a2463cf7eb8dc5bad7299f278ece0f524a5d95d3c259ee04c29a19ae745ffb66"):
                            current.save(out/"before-protect.png")
                            report["protect_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"725","312","click","1"],check=True,timeout=5)
                            report["protect_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_NEW_LAB_SCREEN_LOCK_NOT_NOW_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=protect_shot()
                                filename=f"after-protect-{seconds}s.png"
                                observed.save(out/filename)
                                report["protect_test"]["after_frames"].append({"file":filename,"regions_changed":protect_hashes(observed)!=candidate})
                                save()
                        save()
                # Confirm the normal setup choice for this newly created account-free guest.
                # Never remove or bypass an existing screen lock. Exact reviewed dialog
                # fingerprints come from artifact 16262233826 / after-protect-20s.png.
                if (report["protect_test"]["status"]=="input_sent_visual_review_required" and
                    report["lock_confirmation_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geometry=(out/"window-geometry.txt").read_text()
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def lock_dialog_hashes(im):
                            return tuple(hashlib.sha256(im.crop(rect).tobytes()).hexdigest() for rect in
                                         ((390,305,890,400),(795,405,899,451),(710,405,790,451)))
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        candidate=lock_dialog_hashes(current)
                        report["lock_confirmation_test"]["last_candidate"]=list(candidate)
                        lock_dialog_targets={
                            ("11220165a234871b9270d32d7a085d0a9e9724c440b0bbb29c93e66a33a7424c",
                             "e7be6d7e0f62c06f5af8c970531746429ed52ed2e10be7b37cd5d6e034a21ed8",
                             "be7de2b070ca717b437211d3b6b5cfc0f6ac0e2cab007399f498d7fb942246ee"):"428",
                            # Compact fresh-setup dialog observed in artifact 16296436279.
                            ("b6f456520d55a88a9052ab10a5182cdf138d9d4e4bcf0e54883e6e26b066ca26",
                             "f94ab469a99af55213189d9c75c340ce4f1b6ff036301abd5ff1e4706b686801",
                             "1426c58cd44b7575973ada9d3669742280f1ae5921ab5c26d197ebf4eb2217e0"):"416",
                        }
                        confirm_y=lock_dialog_targets.get(candidate)
                        if confirm_y is not None:
                            current.save(out/"before-lock-confirmation.png")
                            report["lock_confirmation_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"846",confirm_y,"click","1"],check=True,timeout=5)
                            report["lock_confirmation_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_FRESH_SETUP_SKIP_LOCK_CONFIRMATION_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-lock-confirmation-{seconds}s.png"
                                observed.save(out/filename)
                                report["lock_confirmation_test"]["after_frames"].append({"file":filename,"regions_changed":lock_dialog_hashes(observed)!=candidate})
                                save()
                        save()
                # Theme page, reviewed from artifact 16265461692; retain current Light theme.
                if (report["lock_confirmation_test"]["status"]=="input_sent_visual_review_required" and
                    report["theme_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geometry=(out/"window-geometry.txt").read_text()
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def theme_hashes(im):
                            return tuple(hashlib.sha256(im.crop(rect).tobytes()).hexdigest() for rect in
                                         ((42,115,350,175),(675,650,1235,718),(675,488,1232,548)))
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        candidate=theme_hashes(current)
                        report["theme_test"]["last_candidate"]=list(candidate)
                        if candidate==("da6bea13f4b9474f822007306d7611fab5731daed895bff08716685d09c9b18c",
                                       "fd3e704f8cb5436c277850203eac44dcce7dac0c537bdc54b4094fc2bd160f06",
                                       "d5e94486d7ff9e7e436ea9b2e182a029360628ea2ca9c1d95a62caf843d20d34"):
                            current.save(out/"before-theme.png")
                            report["theme_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"954","684","click","1"],check=True,timeout=5)
                            report["theme_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_THEME_NEXT_CLICK_SENT",flush=True)
                            for seconds in (3,10,20):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-theme-{seconds}s.png"
                                observed.save(out/filename)
                                report["theme_test"]["after_frames"].append({"file":filename,"regions_changed":theme_hashes(observed)!=candidate})
                                save()
                        save()
                # Finish fresh setup with the existing gesture navigation choice.
                # Reviewed artifact 16266675432: identical region hashes across 3,10,20s captures.
                if (report["theme_test"]["status"]=="input_sent_visual_review_required" and
                    report["finish_setup_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geometry=(out/"window-geometry.txt").read_text()
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def finish_hashes(im):
                            return tuple(hashlib.sha256(im.crop(rect).tobytes()).hexdigest() for rect in
                                         ((42,115,420,215),(675,650,1235,718),(675,488,1232,548)))
                        current=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        candidate=finish_hashes(current)
                        report["finish_setup_test"]["last_candidate"]=list(candidate)
                        if candidate==("b25cedfa794cfbf1cdd7426d8680917709f028677866f641382ddda50199e68d",
                                       "72adb45f9cbb765035ecf63757db07ef1c00bc748455d117b098c898114502ce",
                                       "880c4d4a369d599db58fac498e3e6aaa519c07509da6a929f7758554217313fe"):
                            current.save(out/"before-finish-setup.png")
                            report["finish_setup_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"954","684","click","1"],check=True,timeout=5)
                            report["finish_setup_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_FINISH_SETUP_CLICK_SENT",flush=True)
                            for seconds in (3,10,20,60):
                                time.sleep(seconds)
                                observed=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                                filename=f"after-finish-setup-{seconds}s.png"
                                observed.save(out/filename)
                                report["finish_setup_test"]["after_frames"].append({"file":filename,"regions_changed":finish_hashes(observed)!=candidate})
                                save()
                        save()
                # Normal first-use gesture tutorial. All three regions were identical
                # in four independently captured post-Finish frames and final guest-12.
                if (report["finish_setup_test"]["status"]=="input_sent_visual_review_required" and
                    report["home_gesture_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geometry=(out/"window-geometry.txt").read_text()
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def tutorial_hashes(im):
                            return tuple(hashlib.sha256(im.crop(rect).tobytes()).hexdigest() for rect in
                                         ((310,175,970,450),(550,660,730,690),(600,580,680,648)))
                        def tutorial_frame():
                            return ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        expected=("6ae7b6af958acfb17459ad43eb09bbcfa89a021aee15b20980f89f731787a93d",
                                  "1959256e11b1a653f62960b44e8a7d9ecd3c36b099bf5c804d6d1f8db7c84494",
                                  "7e4be77fd0d5181752decbb7eba98712f92aa88a0b9fbf39bb6fc3ede6dfffa6")
                        current=tutorial_frame()
                        report["home_gesture_test"]["last_candidate"]=list(tutorial_hashes(current))
                        if tutorial_hashes(current)==expected:
                            current.save(out/"before-home-gesture.png")
                            report["home_gesture_test"]={"status":"matched","frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"640","698","mousedown","1"],check=True,timeout=5)
                            try:
                                for y in range(680,299,-20):
                                    subprocess.run(["xdotool","mousemove","--window",windows[0],"640",str(y)],check=True,timeout=5)
                                    time.sleep(0.025)
                            finally:
                                subprocess.run(["xdotool","mouseup","1"],check=True,timeout=5)
                            report["home_gesture_test"]["status"]="input_sent_visual_review_required"
                            print("GUEST_HOME_SWIPE_SENT",flush=True)
                            for seconds in (3,10,20,60):
                                time.sleep(seconds)
                                observed=tutorial_frame()
                                filename=f"after-home-gesture-{seconds}s.png"
                                observed.save(out/filename)
                                report["home_gesture_test"]["after_frames"].append({"file":filename,"regions_changed":tutorial_hashes(observed)!=expected})
                                save()
                        save()
                # Five independently reviewed desktop screenshots from artifact
                # 16270603485 match these regions. Exclude the changing clock.
                if (report["home_gesture_test"]["status"]=="input_sent_visual_review_required" and
                    report["desktop_settings_test"]["status"]=="not_attempted" and method=="xvfb_full_display"):
                    geometry=(out/"window-geometry.txt").read_text()
                    if ("-geometry 1280x720+0+0" in geometry and len(windows)==1 and
                        "QEMU (DriveBridge Android 17 LAB-0)" in geometry):
                        def desktop_hashes(im):
                            return tuple(hashlib.sha256(im.crop(rect).tobytes()).hexdigest() for rect in
                                         ((60,43,118,113),(500,663,900,719),(300,180,520,350)))
                        def desktop_frame():
                            return ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                        expected=("1a4cbd364c0fd423a67bc1bbf834acec1736864c5ff96592d4f590b64da0d2a5",
                                  "4b7ec66e81e5c6c7893d7932c18c96c3628fc149944f17eca072b69f86df04ba",
                                  "8b0c02593b659a9947f228dedda1351b1a9dd0dcb421dc9ebd290ad4e8c708e9")
                        current=desktop_frame()
                        report["desktop_settings_test"]["last_candidate"]=list(desktop_hashes(current))
                        if desktop_hashes(current)==expected:
                            current.save(out/"desktop-verified-before-settings.png")
                            report["desktop_settings_test"]={"status":"desktop_matched","desktop_match":True,"frame":i,"after_frames":[]}
                            save()
                            subprocess.run(["xdotool","windowfocus",windows[0]],check=True,timeout=5)
                            # Actual Settings gear center: (858, 692) in reviewed 1280x720 frame.
                            subprocess.run(["xdotool","mousemove","--window",windows[0],"858","692","click","1"],check=True,timeout=5)
                            report["desktop_settings_test"]["status"]="input_sent_visual_review_required"
                            print("FULL_GUEST_DESKTOP_SETTINGS_CLICK_SENT",flush=True)
                            for seconds in (3,10,20,60):
                                time.sleep(seconds)
                                observed=desktop_frame()
                                filename=f"after-desktop-settings-{seconds}s.png"
                                observed.save(out/filename)
                                report["desktop_settings_test"]["after_frames"].append({"file":filename,"regions_changed":desktop_hashes(observed)!=expected})
                                save()
                        save()
            report["outcome"]="CAPTURED_REQUIRES_VISUAL_AND_RUNTIME_REVIEW"
            if report["input_test"]["status"]=="not_attempted":
                raise RuntimeError("No verified welcome match; Start input was not attempted")
            if not any(f["welcome_regions_changed"] for f in report["input_test"].get("frame_changes",[])):
                raise RuntimeError("No observed change in welcome regions after input")
            if report["language_test"]["status"]=="not_attempted":
                raise RuntimeError("No verified Language match; English selection not attempted")
            if not any(f["language_regions_changed"] for f in report["language_test"].get("after_frames",[])):
                raise RuntimeError("No observed change in language regions after input")
            if report["offline_test"]["status"]=="not_attempted":
                raise RuntimeError("No verified Internet page match; offline Skip not attempted")
            if not any(f["internet_regions_changed"] for f in report["offline_test"].get("after_frames",[])):
                raise RuntimeError("No observed change after offline Skip")
            if report["datetime_test"]["status"]=="not_attempted" or not any(f["regions_changed"] for f in report["datetime_test"].get("after_frames",[])):
                raise RuntimeError("Date and time transition not observed")
            if report["restore_test"]["status"]=="not_attempted" or not any(f["regions_changed"] for f in report["restore_test"].get("after_frames",[])):
                raise RuntimeError("Restore skip transition not observed")
            if report["location_test"]["status"]=="not_attempted" or not any(f["regions_changed"] for f in report["location_test"].get("after_frames",[])):
                raise RuntimeError("Location page transition not observed")
            if report["features_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["features_test"].get("after_frames",[])):
                raise RuntimeError("Features page transition not observed")
            if report["protect_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["protect_test"].get("after_frames",[])):
                raise RuntimeError("New lab screen lock choice transition not observed")
            if report["lock_confirmation_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["lock_confirmation_test"].get("after_frames",[])):
                raise RuntimeError("Fresh guest lock confirmation transition not observed")
            if report["theme_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["theme_test"].get("after_frames",[])):
                raise RuntimeError("Theme page transition not observed")
            if report["finish_setup_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["finish_setup_test"].get("after_frames",[])):
                raise RuntimeError("Finish setup page transition not observed")
            if report["home_gesture_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["home_gesture_test"].get("after_frames",[])):
                raise RuntimeError("Reviewed home gesture transition not observed")
            if report["desktop_settings_test"]["status"]!="input_sent_visual_review_required" or not any(f["regions_changed"] for f in report["desktop_settings_test"].get("after_frames",[])):
                raise RuntimeError("Reviewed desktop Settings input transition not observed")
            if writable:
                # Request orderly ACPI poweroff after the normal UI test. Never
                # classify SIGTERM or forced reset as a clean guest shutdown.
                shutdown={"requested":True,"confirmed":False,"events":power_events,"observations":[]}
                report["guest_shutdown"]=shutdown
                before_powerdown=ImageGrab.grab(xdisplay=os.environ["DISPLAY"])
                before_powerdown.save(out/"before-acpi-powerdown.png")
                save()
                requested_at=time.monotonic()
                qmp("system_powerdown")
                for elapsed in (3,15,45,90):
                    try:
                        proc.wait(timeout=max(0,requested_at+elapsed-time.monotonic()))
                        break
                    except subprocess.TimeoutExpired:
                        observed={"elapsed_seconds":round(time.monotonic()-requested_at,2)}
                        try:
                            observed["vm_status"]=qmp("query-status")
                        except (EOFError,OSError) as failure:
                            observed["qmp_error"]=str(failure)
                        if proc.poll() is None:
                            name=f"after-acpi-powerdown-{elapsed}s.png"
                            ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).save(out/name)
                            observed["display"]=name
                        shutdown["observations"].append(observed)
                        save()
                if proc.poll() is not None:
                    # The exited QEMU may still have a shutdown event buffered.
                    try:
                        while True:
                            receive()
                    except (EOFError,OSError):
                        pass
                    shutdown["exit_code"]=proc.returncode
                    shutdown["confirmed"]=(proc.returncode==0 and any(
                        event["event"]=="SHUTDOWN" and event.get("data",{}).get("guest") is True
                        and event["data"].get("reason")=="guest-shutdown" for event in power_events))
                    if not shutdown["confirmed"]:
                        shutdown["error"]="QEMU exit lacked confirmed normal guest shutdown"
                else:
                    shutdown["error"]="ACPI poweroff did not exit within 90 seconds"
                save()
                if not shutdown["confirmed"]:
                    raise RuntimeError("Writable guest clean shutdown not confirmed")
                print("WRITABLE_GUEST_POWERDOWN_CONFIRMED_REBOOT_STILL_REQUIRED",flush=True)

    except Exception as exc:
        report["error"]=str(exc)[:500]
        raise
    finally:
        proc.terminate()
        try:proc.wait(timeout=10)
        except subprocess.TimeoutExpired:proc.kill();proc.wait()
        save()
