#!/usr/bin/env python3
"""Second cold boot of the same disposable x86 LAB disk, without setup clicks.

This test does not accept snapshots, a newly prepared disk, or forced shutdown.
Desktop evidence proves setup retention only, not persistence of arbitrary apps.
"""
import hashlib
import json
import os
import pathlib
import subprocess
import sys
import time

REGIONS=((60,43,118,113),(500,663,900,719),(300,180,520,350))
EXPECTED=("1a4cbd364c0fd423a67bc1bbf834acec1736864c5ff96592d4f590b64da0d2a5",
          "4b7ec66e81e5c6c7893d7932c18c96c3628fc149944f17eca072b69f86df04ba",
          "8b0c02593b659a9947f228dedda1351b1a9dd0dcb421dc9ebd290ad4e8c708e9")

def desktop_match(image):
    return image.size==(1280,720) and tuple(
        hashlib.sha256(image.convert("RGB").crop(rect).tobytes()).hexdigest()
        for rect in REGIONS)==EXPECTED

def self_test(directory):
    from PIL import Image
    root=pathlib.Path(directory)
    # The exact same previously verified desktop regions, never a fabricated positive.
    with Image.open(root/"desktop-verified-before-settings.png") as positive:
        assert desktop_match(positive)
        changed=positive.convert("RGB")
        changed.paste("black",REGIONS[1])
        assert not desktop_match(changed)
    with Image.open(root/"before-home-gesture.png") as negative:
        assert not desktop_match(negative)
    with Image.open(root/"after-desktop-settings-60s.png") as negative:
        assert not desktop_match(negative)
    print("REBOOT_DESKTOP_RECOGNITION_TESTS 4/4")

def main(disk,code,vars_file,first_report,out):
    from PIL import ImageGrab
    root=pathlib.Path(os.environ["RUNNER_TEMP"]).resolve()
    disk=disk.resolve()
    first=json.loads(first_report.read_text())
    if disk.parent!=root or disk.name!="db-writable-lab.img" or disk.stat().st_size!=8*1024**3:
        raise ValueError("Expected the existing prepared runner-local disk")
    if first.get("boot_media")!="verified-writable-usb" or not first.get("guest_shutdown",{}).get("confirmed"):
        raise RuntimeError("First boot or shutdown evidence missing")
    out.mkdir(parents=True,exist_ok=True)
    result={"scope":"Second cold boot of same x86 LAB media; no setup input sent",
            "setup_retention_verified":False,"app_data_retention_verified":False,
            "production_eligible":False,"frames":[]}
    def save():
        (out/"reboot-report.json").write_text(json.dumps(result,indent=2)+"\n")
    save()
    cmd=["qemu-system-x86_64","-enable-kvm","-cpu","host","-smp","4","-m","6144",
         "-machine","q35,vmport=off","-name","DriveBridge Android 17 LAB-REBOOT",
         "-global","ICH9-LPC.disable_s3=1","-global","ICH9-LPC.disable_s4=1",
         "-device","virtio-vga-gl,xres=1280,yres=720","-display","sdl,gl=on",
         "-device","qemu-xhci","-device","usb-tablet","-device","usb-kbd","-nic","none",
         "-drive",f"if=pflash,format=raw,readonly=on,file={code}",
         "-drive",f"if=pflash,format=raw,file={vars_file}",
         "-drive",f"if=none,id=dbpersist,format=raw,file={disk},cache=writeback",
         "-device","usb-storage,drive=dbpersist,bootindex=1",
         "-serial",f"file:{out/'reboot-serial.log'}","-monitor","none","-no-reboot"]
    with (out/"reboot-qemu.log").open("wb") as log:
        proc=subprocess.Popen(cmd,stdout=log,stderr=subprocess.STDOUT)
        try:
            started=time.monotonic()
            consecutive=0
            for i in range(30):
                time.sleep(15)
                if proc.poll() is not None:
                    raise RuntimeError("VM exited before desktop proof")
                windows=subprocess.run(["xdotool","search","--onlyvisible","--name","DriveBridge Android 17 LAB-REBOOT"],
                    capture_output=True,text=True,timeout=5).stdout.split()
                if len(windows)!=1:
                    continue
                window=windows[0]
                subprocess.run(["xdotool","windowmove",window,"0","0"],check=True,timeout=5)
                geom=subprocess.run(["xwininfo","-id",window],check=True,capture_output=True,text=True,timeout=5).stdout
                if "-geometry 1280x720+0+0" not in geom:
                    continue
                im=ImageGrab.grab(xdisplay=os.environ["DISPLAY"]).convert("RGB").crop((0,0,1280,720))
                filename=f"reboot-{i:02d}.png"
                im.save(out/filename)
                match=desktop_match(im)
                consecutive=consecutive+1 if match else 0
                result["frames"].append({"file":filename,"elapsed_seconds":round(time.monotonic()-started,2),
                                         "desktop_match":match})
                save()
                if consecutive>=3:
                    result["setup_retention_verified"]=True
                    result["outcome"]="DESKTOP_REAPPEARED_WITHOUT_SETUP_INPUT"
                    save()
                    print(result["outcome"],flush=True)
                    return
            raise RuntimeError("No sustained recognized desktop on second boot; review captured frames")
        finally:
            # Disposable LAB, no future persistence claim based on this termination.
            if proc.poll() is None:
                proc.terminate()
                try:proc.wait(timeout=10)
                except subprocess.TimeoutExpired:proc.kill();proc.wait()
            save()

if __name__=="__main__":
    if len(sys.argv)==3 and sys.argv[1]=="--self-test":
        self_test(sys.argv[2])
    else:
        main(*map(pathlib.Path,sys.argv[1:6]))
