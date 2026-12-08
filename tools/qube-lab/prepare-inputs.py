#!/usr/bin/env python3
"""Prepare pinned public QubeVM APK and full FOSS Android guest; no accounts."""
import hashlib
import json
import pathlib
import re
import subprocess
import sys
import urllib.request
import zipfile

TAG = "7.1.6"
COMMIT = "7723b0feaab3b24a62b0c2da6959ce02adbd8f86"
ISO = "Bliss-v16.9.7-x86_64-OFFICIAL-foss-20240911.iso"
ISO_SHA = "0f38520bd2bd43e1426a03ee5a8235bbddafb77ec9e6ff6b2670234e23360adc"
OUT = pathlib.Path(sys.argv[1])
OUT.mkdir(parents=True, exist_ok=True)

def curl(url, output):
    subprocess.run(["curl", "--fail", "--location", "--retry", "3", "--retry-delay", "3", "--connect-timeout", "30", "--max-time", "900", "--proto", "=https", "--proto-redir", "=https", "--output", str(output), url], check=True)

def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()

meta = OUT / "release.json"
curl("https://api.github.com/repos/rhn-1k/QubeVM/releases/tags/" + TAG, meta)
release = json.loads(meta.read_text())
assert release["tag_name"] == TAG and not release["draft"]
# Exact release, pinned source tag. Do not substitute latest or third-party APK.
tag_meta = OUT / "tag.json"
curl("https://api.github.com/repos/rhn-1k/QubeVM/git/ref/tags/" + TAG, tag_meta)
obj = json.loads(tag_meta.read_text())["object"]
if obj["type"] == "tag":
    tag_object = OUT / "tag-object.json"
    curl("https://api.github.com/repos/rhn-1k/QubeVM/git/tags/" + obj["sha"], tag_object)
    obj = json.loads(tag_object.read_text())["object"]
assert obj["type"] == "commit" and obj["sha"] == COMMIT
matches = [a for a in release["assets"] if re.fullmatch(r"qube-q11\.1\.3-android-x86_64-release\.apk", a["name"])]
if len(matches) != 1:
    raise RuntimeError("Pinned QEMU 11.1.3 x86_64 APK not uniquely present: " + repr([a["name"] for a in release["assets"]]))
asset = matches[0]
expected = asset.get("digest", "")
assert re.fullmatch(r"sha256:[0-9a-f]{64}", expected), "Release digest absent"
assert asset["browser_download_url"] == "https://github.com/rhn-1k/QubeVM/releases/download/" + TAG + "/" + asset["name"]
apk = OUT / "QubeVM-lab.apk"
curl(asset["browser_download_url"], apk)
assert apk.stat().st_size == asset["size"] and digest(apk) == expected[7:], "APK integrity mismatch"
with zipfile.ZipFile(apk) as archive:
    libs = [n for n in archive.namelist() if n.startswith("lib/x86_64/") and n.endswith(".so")]
    assert libs, "Missing x86_64 native libraries"
    (OUT / "native-inventory.txt").write_text("\n".join(libs) + "\n")
print("PINNED_QUBE_APK_VERIFIED", flush=True)
guest = OUT / ISO
curl("https://downloads.sourceforge.net/project/blissos-x86/Official/BlissOS16/FOSS/Generic/" + ISO, guest)
assert digest(guest) == ISO_SHA, "Guest ISO integrity mismatch"
with guest.open("rb") as f:
    f.seek(16 * 2048 + 1)
    assert f.read(5) == b"CD001", "Not an ISO9660 image"
print("FULL_ANDROID13_ISO_VERIFIED", flush=True)
(OUT / "input-report.json").write_text(json.dumps({"candidate":"QubeVM", "tag":TAG,"source_commit":COMMIT,"apk_asset":asset["name"],"apk_sha256":expected[7:],"apk_bytes":apk.stat().st_size,"guest":ISO,"guest_sha256":ISO_SHA,"guest_bytes":guest.stat().st_size,"scope":"account-free research only; no guest boot claimed"}, indent=2)+"\n")
