#!/usr/bin/env python3
"""Prepare an account-free x86 LAB virtual USB disk, not a production guest.

Upstream documents a writable ISO-mode FAT32 USB with pc.live=1 pc.persist=1.
No physical disk, root mount, network or guest security policy change is used.
The base image's existing permissive boot configuration remains LAB-only.
"""
import hashlib
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile

ISO_SHA="fee8b5e457c646f7b6f2f0c8cfe3463f3fae733f8f9056ae86ca90acbe5b17a3"
SECTOR=512
START=2048
DISK_BYTES=8*1024**3
COUNT=DISK_BYTES//SECTOR-2*START
ESP_TYPE="C12A7328-F81F-11D2-BA4B-00A0C93EC93B"
CRITICAL=["EFI/BOOT/BOOTX64.EFI","EFI/BOOT/grubx64.efi","lineage/kernel",
          "lineage/initrd.img","lineage/install-live.id","lineage/system.img","boot/grub/grub.cfg"]

def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream,"sha256").hexdigest()

def run(*args,**kwargs):
    return subprocess.run(args,check=True,timeout=240,**kwargs)

def prepare(iso,disk,out):
    iso=iso.resolve()
    out.mkdir(parents=True,exist_ok=True)
    if disk.exists() or disk.is_symlink() or not disk.parent.is_dir() or disk.suffix!=".img":
        raise ValueError("Expected a new regular .img file in an existing LAB directory")
    if digest(iso)!=ISO_SHA:
        raise ValueError("ISO digest mismatch")
    if shutil.disk_usage(disk.parent).free<7*1024**3:
        raise RuntimeError("Insufficient free space for disposable media preparation")
    report={"scope":"x86 disposable writable LAB boot media; no boot, persistence or production security claim",
            "iso_sha256":ISO_SHA,"disk_bytes":DISK_BYTES,"partition_start_sector":START,
            "partition_sectors":COUNT,"files":[],"persistence_verified":False,"production_eligible":False}
    def save():
        (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
    save()
    with tempfile.TemporaryDirectory(prefix="db-writable-usb-",dir=disk.parent) as tmp:
        staging=pathlib.Path(tmp)/"root"
        run("xorriso","-osirrox","on","-indev",str(iso),"-extract","/",str(staging),
            stdout=subprocess.DEVNULL)
        for item in staging.rglob("*"):
            if item.is_symlink() or not (item.is_dir() or item.is_file()):
                raise ValueError("Unexpected ISO entry")
            if item.is_file() and item.stat().st_size>=2**32:
                raise ValueError("File exceeds FAT32 maximum")
        for name in CRITICAL:
            if not (staging/name).is_file() or not (staging/name).stat().st_size:
                raise ValueError("Missing critical media file: "+name)
        config=staging/"boot/grub/grub.cfg"
        original=config.read_text()
        anchor='menuentry "LineageOS (persistent: keep data on the USB stick)" {'
        if original.count(anchor)!=1 or original.count("set default=0")!=1:
            raise ValueError("Unexpected boot menu")
        block=original.split(anchor,1)[1].split("}",1)[0]
        if not all(arg in block for arg in ("pc.live=1","pc.persist=1","pc.id=live","androidboot.selinux=permissive")):
            raise ValueError("Unrecognized persistent mode")
        # Select the existing second menu entry. Do not add kernel flags.
        if original.split(anchor,1)[0].count("menuentry ")!=1:
            raise ValueError("Persistent entry is not index 1")
        # ISO extraction preserves the original read-only permissions. Only
        # the disposable, validated staging file may become writable.
        config.chmod(config.stat().st_mode | 0o200)
        config.write_text(original.replace("set default=0","set default=1",1))
        (out/"original-grub.cfg").write_text(original)
        (out/"lab-grub.cfg").write_text(config.read_text())
        # Create only a new sparse regular file. Never pass /dev paths to format tools.
        with disk.open("xb") as f:
            f.truncate(DISK_BYTES)
        layout=f"label: gpt\nunit: sectors\n\nstart={START}, size={COUNT}, type={ESP_TYPE}\n"
        run("sfdisk","--no-reread","--no-tell-kernel",str(disk),input=layout,text=True)
        partition=json.loads(run("sfdisk","--json",str(disk),capture_output=True,text=True).stdout)
        (out/"partition.json").write_text(json.dumps(partition,indent=2)+"\n")
        parts=partition["partitiontable"]["partitions"]
        if len(parts)!=1 or parts[0]["start"]!=START or parts[0]["size"]!=COUNT or parts[0]["type"].upper()!=ESP_TYPE:
            raise ValueError("Partition layout readback failed")
        run("mkfs.fat","-F","32","-n","DBLAB","--offset",str(START),str(disk),str(COUNT//2))
        spec=str(disk)+"@@"+str(START*SECTOR)
        run("mcopy","-s","-i",spec,*[str(p) for p in sorted(staging.iterdir())],"::/")
        listing=run("mdir","-i",spec,"::/lineage",capture_output=True,text=True).stdout
        (out/"fat-directory.txt").write_text(listing)
        for name in CRITICAL:
            expected=digest(staging/name)
            # Read from the FAT32 image itself, not the extracted source.
            proc=subprocess.Popen(["mtype","-i",spec,"::/"+name],stdout=subprocess.PIPE)
            try:
                actual=hashlib.file_digest(proc.stdout,"sha256").hexdigest()
                if proc.wait(timeout=120)!=0 or actual!=expected:
                    raise RuntimeError("Media readback digest mismatch: "+name)
            finally:
                if proc.poll() is None:
                    proc.kill()
                    proc.wait()
                proc.stdout.close()
            report["files"].append({"path":name,"bytes":(staging/name).stat().st_size,"sha256":actual})
            print("VERIFIED_WRITABLE_DISK_FILE",name,actual,flush=True)
            save()
        # Actual write/read/delete test on the virtual FAT32 volume.
        sample=pathlib.Path(tmp)/"write-probe.txt"
        sample.write_bytes(b"DriveBridge disposable LAB storage probe\n")
        run("mcopy","-i",spec,str(sample),"::/DBPROBE.TXT")
        readback=run("mtype","-i",spec,"::/DBPROBE.TXT",capture_output=True).stdout
        if readback!=sample.read_bytes():
            raise RuntimeError("Writable volume probe mismatch")
        run("mdel","-i",spec,"::/DBPROBE.TXT")
        if digest(iso)!=ISO_SHA:
            raise RuntimeError("Source ISO changed")
        report.update({"write_read_delete_verified":True,"boot_menu_default":1,
                       "fat32_userdata_limit_bytes":2**32-1,"source_iso_unchanged":True,
                       "prepared_media_verified":True})
        save()
        print("WRITABLE_X86_LAB_MEDIA_VERIFIED_NO_GUEST_BOOT_CLAIM",flush=True)

if __name__=="__main__":
    prepare(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]),pathlib.Path(sys.argv[3]))
