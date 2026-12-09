#!/usr/bin/env python3
"""Stage original upstream GPL native libraries for a disposable CI-only load test.
Do not commit binaries, upload the combined APK, or claim source reproducibility.
"""
import hashlib,json,pathlib,re,shutil,subprocess,sys,zipfile
if len(sys.argv) not in (5,6):
    raise SystemExit("usage: stage-native-load-lab.py APK UPSTREAM APP EVIDENCE [x86_64|arm64-v8a]")
apk,upstream,app,out=map(pathlib.Path,sys.argv[1:5])
abi=sys.argv[5] if len(sys.argv)==6 else "x86_64"
profiles={
    "x86_64": {
        "donor":"0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628",
        "elf_machine":62,
        "engine":"979c533307035b8313cbf0616b040200f04c9a4dcad76161204b5e849f5cad05",
    },
    "arm64-v8a": {
        "donor":"37c633b161182e7c600f8401f74429ef6914abb6bef293ab67fb9d72916cb727",
        "elf_machine":183,
        "engine":"2cebb2168b2fb75ddbf29216fe5e8f394589519fa655303724b71c33f92e5b76",
        "jni":"586a8f3965775dfbb7d790dab40dd70c7ef140d202c7817f259c675a95cb3958",
    },
}
assert abi in profiles, "Unsupported host ABI"
profile=profiles[abi]
out.mkdir(parents=True,exist_ok=True)
with apk.open("rb") as f:
    assert hashlib.file_digest(f,"sha256").hexdigest()==profile["donor"], "Wrong host donor APK"
assert subprocess.check_output(["git","-C",str(upstream),"rev-parse","HEAD"],text=True).strip()=="7723b0feaab3b24a62b0c2da6959ce02adbd8f86"
assert "GNU GENERAL PUBLIC LICENSE" in (upstream/"COPYING").read_text()
dest=app/"src/debug/jniLibs"/abi
assert not dest.exists()
dest.mkdir(parents=True)
inventory=[]
with zipfile.ZipFile(apk) as z:
    for entry in z.infolist():
        if not re.fullmatch(r"lib/"+re.escape(abi)+r"/lib[A-Za-z0-9_.+-]+\.so",entry.filename):continue
        name=pathlib.PurePosixPath(entry.filename).name
        # Keep the actual native dependency family, but not unrelated QEMU architectures.
        if name.startswith("libqemu-system-") and name!="libqemu-system-aarch64.so":continue
        assert 0<entry.file_size<=256*1024*1024
        target=dest/name
        with z.open(entry) as src,target.open("xb") as dst:shutil.copyfileobj(src,dst)
        with target.open("rb") as f:
            header=f.read(20)
            assert header[:6]==b"\x7fELF\x02\x01" and int.from_bytes(header[18:20],"little")==profile["elf_machine"], name
            f.seek(0)
            sha=hashlib.file_digest(f,"sha256").hexdigest()
        inventory.append({"name":name,"bytes":entry.file_size,"sha256":sha})
        (out/(name+".dynamic.txt")).write_text(subprocess.check_output(["readelf","-d",str(target)],text=True))
names={x["name"] for x in inventory}
assert {"libqube.so","libqemu-system-aarch64.so"}<=names
assert next(x for x in inventory if x["name"]=="libqemu-system-aarch64.so")["sha256"]==profile["engine"]
if "jni" in profile:
    assert next(x for x in inventory if x["name"]=="libqube.so")["sha256"]==profile["jni"]
# The actual upstream frontend passes an initialized ROM directory to -L.
# Include the bounded ARM64 PCI/display ROM set from the same pinned donor.
# UEFI code/vars remain explicit, independently verified guest disk inputs.
roms={
    "vgabios-virtio.bin": (39424,"02853140c262001ecb7245b151ffe47a0f0c79767a6fb2a9eb60f5f1938c5cee"),
    "vgabios-ramfb.bin": (28672,"24f6b98b2c263f3f562b1180df23e949f7dd27f194fa26aeba27f36bbf6265c6"),
    "efi-virtio.rom": (160768,"26be36901db7f8181c306cc62bd74891d8646528965a78e40cceadba5dd7c8e7"),
    "pxe-virtio.rom": (60416,"6994337fe07783a6233072e33771dc4f58260edc3269debe677a5227b264bfdc"),
    "keymaps/en-us": (27086,"52cf4c523e686078699ed58761c7e1443080305237a5f67a3716832570c5c8e5"),
}
rom_dest=app/"src/debug/assets/db-guest-roms"
assert not rom_dest.exists()
rom_inventory=[]
with zipfile.ZipFile(apk) as z:
    for name,(size,digest) in sorted(roms.items()):
        entry=z.getinfo("assets/roms/"+name)
        assert entry.file_size==size, name
        payload=z.read(entry)
        assert hashlib.sha256(payload).hexdigest()==digest, name
        target=rom_dest/name
        target.parent.mkdir(parents=True,exist_ok=True)
        with target.open("xb") as f:f.write(payload)
        rom_inventory.append({"name":name,"bytes":size,"sha256":digest})
(out/"rom-inventory.json").write_text(json.dumps({"host_abi":abi,"roms":rom_inventory},indent=2)+"\n")
print("PINNED_GUEST_ROMS_STAGED",len(rom_inventory))
# The phone import path requires the same two pinned firmware inputs as CI.
# Do not add the large firmware assets to ordinary x86_64 observation builds.
if abi=="arm64-v8a":
    firmware_dest=app/"src/debug/assets/db-guest-firmware"
    assert not firmware_dest.exists()
    firmware_dest.mkdir(parents=True)
    firmware={
        "QUBE_ARM_EFI.fd":"87881a90c57a8526e87415d33ccdb5babef9161f7fdad1bbc277e8c7fbf54482",
        "QUBE_ARM_VARS.fd":"b3b855c5a80310168051164986855692d1bdb06e67619856177965cd87c6774f",
    }
    firmware_inventory=[]
    with zipfile.ZipFile(apk) as z:
        for name,digest in firmware.items():
            entry=z.getinfo("assets/roms/"+name)
            assert entry.file_size==67108864,name
            target=firmware_dest/name
            with z.open(entry) as source,target.open("xb") as sink:
                shutil.copyfileobj(source,sink,1024*1024)
            with target.open("rb") as source:
                assert hashlib.file_digest(source,"sha256").hexdigest()==digest,name
            firmware_inventory.append({"name":name,"bytes":67108864,"sha256":digest})
    (out/"firmware-inventory.json").write_text(json.dumps({"firmware":firmware_inventory},indent=2)+"\n")
source=upstream/"qube-android-lib/src/main/java/com/max2idea/android/qube/jni/QubeGfx.java"
target=app/"src/debug/java/com/max2idea/android/qube/jni/QubeGfx.java"
assert not target.exists()
target.parent.mkdir(parents=True,exist_ok=True)
shutil.copyfile(source,target)
adapter=pathlib.Path(__file__).with_name('source')/'arm64'/'VMExecutor.java'
shutil.copyfile(adapter,target.with_name('VMExecutor.java'))
marker=app/"src/androidTest/assets/require-native-lab"
marker.parent.mkdir(parents=True,exist_ok=True)
marker.write_text("CI-only native load gate\n")
shutil.copyfile(upstream/"COPYING",out/"UPSTREAM-COPYING")
(out/"inventory.json").write_text(json.dumps({"scope":"Pinned original binary load in CI only; no redistributed combined APK or running guest claim",
    "source_commit":"7723b0feaab3b24a62b0c2da6959ce02adbd8f86",
    "host_abi":abi,"guest_arch":"aarch64","donor_sha256":profile["donor"],
    "native_libraries":inventory},indent=2)+"\n")
print("PINNED_NATIVE_INPUTS_STAGED",abi,len(inventory))
