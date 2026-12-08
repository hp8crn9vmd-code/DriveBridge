#!/usr/bin/env python3
"""Prepare a pinned, local Wayondroid VANILLA guest ROM; no root, Google account or upload."""
import argparse
import hashlib
import json
import pathlib
import shutil
import tempfile
import urllib.request
import zipfile

BASE = "https://sourceforge.net/projects/waydroid/files/images/"
IMAGES = (
    ("system.img", "system/lineage/waydroid_arm64_only/lineage-20.0-20260927-VANILLA-waydroid_arm64_only-system.zip/download",
     733009660, "a7806741ea8ca5be917d0c66b031d97a60abb7a95031ca5b35c40620b6273ccd"),
    ("vendor.img", "vendor/waydroid_arm64_only/lineage-20.0-20260927-MAINLINE-waydroid_arm64_only-vendor.zip/download",
     77357342, "bd502c53ada5019e0fad3beb6feb248ce45c9ea500870f4725e0d12624baef0a"),
)
X86_IMAGES = (
    ("system.img", "system/lineage/waydroid_x86_64/lineage-20.0-20260927-VANILLA-waydroid_x86_64-system.zip/download",
     847449341, "053552725bf4ae25e2d3f7e6f1947203294aa9d73dc17fe1f3abe646e5d3bd8a"),
    ("vendor.img", "vendor/waydroid_x86_64/lineage-20.0-20260927-MAINLINE-waydroid_x86_64-vendor.zip/download",
     189818687, "d911b8353f6c807b94790b1c41c67e863a9f3dcd1cf3ec0232351398235afd7a"),
)
BLOCK = 1024 * 1024
MAX_IMAGE_BYTES = 8 * 1024**3

def checked_download(url, dest, size, sha):
    digest = hashlib.sha256()
    total = 0
    with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": "DriveBridge-Virtual-Lab/1"}), timeout=60) as src, dest.open("xb") as dst:
        if not src.geturl().startswith("https://"):
            raise ValueError("Non-HTTPS redirect")
        while chunk := src.read(BLOCK):
            total += len(chunk)
            if total > size:
                raise ValueError("Archive exceeds pinned size")
            digest.update(chunk)
            dst.write(chunk)
    if total != size or digest.hexdigest() != sha:
        raise ValueError("Archive size or SHA-256 mismatch")

def extract_exact(archive, name, target):
    digest = hashlib.sha256()
    with zipfile.ZipFile(archive) as zf:
        matches = [info for info in zf.infolist() if info.filename == name and not info.is_dir()]
        if len(matches) != 1 or not 0 < matches[0].file_size <= MAX_IMAGE_BYTES:
            raise ValueError("Expected exactly one bounded image: " + name)
        with zf.open(matches[0]) as src, target.open("xb") as dst:
            while chunk := src.read(BLOCK):
                digest.update(chunk)
                dst.write(chunk)
    return digest.hexdigest()

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=pathlib.Path)
    parser.add_argument("--architecture", choices=("arm64-v8a", "x86_64"), default="arm64-v8a")
    args = parser.parse_args()
    images = IMAGES if args.architecture == "arm64-v8a" else X86_IMAGES
    out = args.output.resolve()
    if out.suffix != ".vrom" or out.exists():
        parser.error("Output must be a new .vrom file")
    if not out.parent.is_dir():
        parser.error("Output directory must already exist")
    if shutil.disk_usage(out.parent).free < 20 * 1024**3:
        parser.error("At least 20 GiB of free workspace required for images and archive")
    with tempfile.TemporaryDirectory(prefix="drivebridge-vrom-", dir=out.parent) as tmp:
        work = pathlib.Path(tmp)
        hashes = {}
        for name, path, size, sha in images:
            print("Downloading and verifying " + name, flush=True)
            archive = work / (name + ".zip")
            checked_download(BASE + path, archive, size, sha)
            hashes[name] = extract_exact(archive, name, work / name)
            archive.unlink()
        manifest = {
            "kind": "waydroid", "displayName": "Waydroid LineageOS 20 VANILLA LAB" if args.architecture == "arm64-v8a" else "Waydroid x86 LAB",
            "androidVersion": "13", "apiLevel": 33,
            "description": "Official paired 2026-09-27 " + args.architecture + " images; no Google apps",
            "supportedAbis": [args.architecture], "sha256": hashes,
        }
        packed = work / "guest.vrom"
        with zipfile.ZipFile(packed, "w", zipfile.ZIP_STORED, allowZip64=True) as zf:
            zf.writestr("manifest.json", json.dumps(manifest, indent=2) + "\n")
            for name in hashes:
                zf.write(work / name, name)
        # Exclusive creation keeps an existing output intact.
        with out.open("xb") as dst, packed.open("rb") as src:
            shutil.copyfileobj(src, dst, BLOCK)
    print(json.dumps(manifest, indent=2))
    print("ROM prepared locally: " + str(out))

if __name__ == "__main__":
    main()
