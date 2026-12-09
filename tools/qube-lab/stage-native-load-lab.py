#!/usr/bin/env python3
"""Stage original upstream GPL native libraries for a disposable CI-only load test.
Do not commit binaries, upload the combined APK, or claim source reproducibility.
"""
import hashlib,json,pathlib,re,shutil,subprocess,sys,zipfile
apk,upstream,app,out=map(pathlib.Path,sys.argv[1:])
out.mkdir(parents=True,exist_ok=True)
with apk.open("rb") as f:
    assert hashlib.file_digest(f,"sha256").hexdigest()=="0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628"
assert subprocess.check_output(["git","-C",str(upstream),"rev-parse","HEAD"],text=True).strip()=="7723b0feaab3b24a62b0c2da6959ce02adbd8f86"
assert "GNU GENERAL PUBLIC LICENSE" in (upstream/"COPYING").read_text()
dest=app/"src/debug/jniLibs/x86_64"
assert not dest.exists()
dest.mkdir(parents=True)
inventory=[]
with zipfile.ZipFile(apk) as z:
    for entry in z.infolist():
        if not re.fullmatch(r"lib/x86_64/lib[A-Za-z0-9_.+-]+\.so",entry.filename):continue
        name=pathlib.PurePosixPath(entry.filename).name
        # Keep the actual native dependency family, but not unrelated QEMU architectures.
        if name.startswith("libqemu-system-") and name!="libqemu-system-aarch64.so":continue
        assert 0<entry.file_size<=256*1024*1024
        target=dest/name
        with z.open(entry) as src,target.open("xb") as dst:shutil.copyfileobj(src,dst)
        header=subprocess.check_output(["readelf","-h",str(target)],text=True)
        assert "Advanced Micro Devices X86-64" in header
        with target.open("rb") as f:sha=hashlib.file_digest(f,"sha256").hexdigest()
        inventory.append({"name":name,"bytes":entry.file_size,"sha256":sha})
        (out/(name+".dynamic.txt")).write_text(subprocess.check_output(["readelf","-d",str(target)],text=True))
names={x["name"] for x in inventory}
assert {"libqube.so","libqemu-system-aarch64.so"}<=names
assert next(x for x in inventory if x["name"]=="libqemu-system-aarch64.so")["sha256"]=="979c533307035b8313cbf0616b040200f04c9a4dcad76161204b5e849f5cad05"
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
    "source_commit":"7723b0feaab3b24a62b0c2da6959ce02adbd8f86","native_libraries":inventory},indent=2)+"\n")
print("PINNED_NATIVE_INPUTS_STAGED",len(inventory))
