#!/usr/bin/env python3
"""Read-only inspection of the exact cached live ISO. No guest or host disk writes.

Report bootloader config and initramfs evidence for persistent Android data.
Do not claim persistence until actual reboot and app-state recovery are tested.
"""
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import tempfile

iso=pathlib.Path(sys.argv[1]).resolve()
out=pathlib.Path(sys.argv[2]).resolve()
out.mkdir(parents=True,exist_ok=True)
with iso.open("rb") as f:
    digest=hashlib.file_digest(f,"sha256").hexdigest()
assert digest=="fee8b5e457c646f7b6f2f0c8cfe3463f3fae733f8f9056ae86ca90acbe5b17a3"

def run(*cmd,timeout=90):
    return subprocess.run(cmd,check=True,capture_output=True,text=True,timeout=timeout).stdout

listing=run("xorriso","-indev",str(iso),"-find","/","-type","f","-exec","lsdl","--")
(out/"iso-files.txt").write_text(listing)
# xorriso uses quoted ISO paths in lsdl output. Do not execute or source their contents.
paths=[]
for line in listing.splitlines():
    m=re.search(r"'(/[^']+)'$",line)
    if m:
        paths.append(m.group(1))
report={"iso_sha256":digest,"scope":"Read-only ISO audit; no boot or persistence proof",
        "boot_configs":[],"initramfs_candidates":[],"observations":[]}
def save():
    (out/"report.json").write_text(json.dumps(report,indent=2)+"\n")
save()
assert paths,"No ISO files enumerated"
configs=[p for p in paths if re.search(r"/(?:grub\.cfg|isolinux\.cfg|syslinux\.cfg|menu\.lst|android\.cfg|boot\.cfg)$",p,re.I)]
ramdisks=[p for p in paths if re.search(r"/(?:initrd(?:\.img)?|initramfs(?:\.img)?)$",p,re.I)]
assert len(configs)<=16 and len(ramdisks)<=4
with tempfile.TemporaryDirectory(prefix="db-iso-audit-") as d:
    tmp=pathlib.Path(d)
    def extract(path,target):
        subprocess.run(["xorriso","-osirrox","on","-indev",str(iso),"-extract",path,str(target)],
                       check=True,capture_output=True,timeout=90)
    for i,path in enumerate(configs):
        target=tmp/f"config-{i}"
        extract(path,target)
        if target.stat().st_size>512*1024:
            raise ValueError("Oversized boot config")
        data=target.read_text(errors="replace")
        evidence=f"boot-config-{i}.txt"
        (out/evidence).write_text(data)
        report["boot_configs"].append({"iso_path":path,"evidence":evidence,"lines":[
            line.strip()[:500] for line in data.splitlines() if re.search(
            r"\b(?:DATA|SRC|INSTALL|AUTO_INSTALL|CREATE_DATA_IMG)=|persist|live",line,re.I)][:80]})
        save()
    for i,path in enumerate(ramdisks):
        target=tmp/f"ramdisk-{i}.img"
        extract(path,target)
        if not 0<target.stat().st_size<=128*1024*1024:
            raise ValueError("Unexpected ramdisk size")
        item={"iso_path":path,"bytes":target.stat().st_size,"unpack_verified":False,"matches":[]}
        report["initramfs_candidates"].append(item)
        dest=tmp/f"unpacked-{i}"
        proc=subprocess.run(["unmkinitramfs",str(target),str(dest)],capture_output=True,text=True,timeout=120)
        if proc.returncode:
            item["unpack_error"]=proc.stderr[-1000:]
            save()
            continue
        item["unpack_verified"]=True
        for f in dest.rglob("*"):
            if f.is_symlink() or not f.is_file() or not 0<f.stat().st_size<=512*1024:
                continue
            data=f.read_bytes()
            if b"\0" in data:continue
            lines=data.decode("utf-8",errors="replace").splitlines()
            matches=[{"line":n,"text":line.strip()[:400]} for n,line in enumerate(lines,1)
                     if re.search(r"\bDATA=|\bSRC=|data\.img|/data\b|persist|mount.*data",line,re.I)]
            if matches:
                item["matches"].append({"file":str(f.relative_to(dest)),"lines":matches[:60]})
                if len(item["matches"])>=25:break
        save()
report["observations"].append("No persistence flag is accepted until its exact handling in boot configuration or init scripts is understood.")
save()
print(json.dumps(report))
if not configs or not ramdisks:
    raise RuntimeError("Boot config or ramdisk not identified; inspect ISO file listing")
print("PINNED_MEDIA_AUDIT_COMPLETE_NO_PERSISTENCE_CLAIM")
