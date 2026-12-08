#!/usr/bin/env python3
"""Extract pinned ARM64 LineageOS 24 VM data only; never execute UTM configuration."""
import hashlib
import json
import pathlib
import shutil
import subprocess
import sys
import zipfile

archive=pathlib.Path(sys.argv[1])
dest=pathlib.Path(sys.argv[2])
out=pathlib.Path(sys.argv[3])
dest.mkdir(parents=True,exist_ok=False)
out.mkdir(parents=True,exist_ok=True)
EXPECTED="a3f70a6fb2b354fe15a18daeaaeae55617d0436c5e4a1e40b710adf51fcc2480"
def sha(p):
    with p.open("rb") as s:return hashlib.file_digest(s,"sha256").hexdigest()
if archive.stat().st_size!=1122574226 or sha(archive)!=EXPECTED:
    raise RuntimeError("Pinned archive integrity mismatch")
manifest={"archive_sha256":EXPECTED,"files":[]}
with zipfile.ZipFile(archive) as z:
    for name in ("vda.qcow2","vdb.qcow2","efi_vars.fd"):
        candidates=[i for i in z.infolist() if not i.is_dir() and pathlib.PurePosixPath(i.filename).name==name and "/Data/" in i.filename and ".utm/" in i.filename]
        if len(candidates)!=1:raise RuntimeError("Missing/ambiguous "+name)
        item=candidates[0]
        if item.file_size<=0 or item.file_size>8*1024**3:raise RuntimeError("Unexpected expanded size: "+name)
        if shutil.disk_usage(dest).free<item.file_size+2*1024**3:raise RuntimeError("Insufficient disk headroom")
        target=dest/name
        with z.open(item) as source,target.open("xb") as sink:
            shutil.copyfileobj(source,sink,1024*1024)
        assert target.stat().st_size==item.file_size
        entry={"name":name,"bytes":target.stat().st_size,"sha256":sha(target)}
        if name.endswith(".qcow2"):
            info=json.loads(subprocess.check_output(["qemu-img","info","--output=json","-f","qcow2",str(target)],text=True))
            if info.get("backing-filename") or info.get("full-backing-filename") or info.get("format-specific",{}).get("data",{}).get("data-file"):
                raise RuntimeError("External disk dependencies prohibited")
            if not 0<info["virtual-size"]<=64*1024**3:raise RuntimeError("Unexpected virtual disk size")
            subprocess.run(["qemu-img","check","-f","qcow2",str(target)],check=True)
            entry["virtual_bytes"]=info["virtual-size"]
        manifest["files"].append(entry)
(out/"arm64-inputs.json").write_text(json.dumps(manifest,indent=2)+"\n")
print("ANDROID17_ARM64_BUNDLE_VERIFIED",flush=True)
