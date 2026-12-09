#!/usr/bin/env python3
"""Verify every pinned native input against an assembled APK.

No APK distribution, native execution, or phone compatibility claim.
The staging inventory is generated only from the SHA-256-pinned donor.
"""
import hashlib
import json
import pathlib
import re
import sys
import zipfile

PROFILES = {
    "x86_64": (62, "0cfe9a68c00b4a73fdf7da106d40d4a4c8f90cdf90e814f3856687d19a65a628",
               "979c533307035b8313cbf0616b040200f04c9a4dcad76161204b5e849f5cad05"),
    "arm64-v8a": (183, "37c633b161182e7c600f8401f74429ef6914abb6bef293ab67fb9d72916cb727",
                  "2cebb2168b2fb75ddbf29216fe5e8f394589519fa655303724b71c33f92e5b76"),
}
def require(condition, message):
    if not condition:
        raise RuntimeError(message)

def verify(apk, manifest, output):
    source = json.loads(manifest.read_text())
    abi = source["host_abi"]
    machine, donor, engine = PROFILES[abi]
    require(source["source_commit"] == "7723b0feaab3b24a62b0c2da6959ce02adbd8f86"
            and source["guest_arch"] == "aarch64"
            and source["donor_sha256"] == donor, "Unexpected native source identity")
    entries = {}
    for item in source["native_libraries"]:
        name = item["name"]
        require(re.fullmatch(r"lib[A-Za-z0-9_.+-]+\.so", name) is not None
                and name not in entries, "Invalid or duplicate library inventory")
        require(isinstance(item["bytes"], int) and 0 < item["bytes"] <= 256*1024*1024
                and re.fullmatch(r"[0-9a-f]{64}", item["sha256"]) is not None,
                "Invalid library size or digest")
        entries[name] = item
    require({"libqube.so", "libqemu-system-aarch64.so"} <= entries.keys(),
            "Required native engine missing from staging inventory")
    require(entries["libqemu-system-aarch64.so"]["sha256"] == engine,
            "Unexpected QEMU engine digest")
    if abi == "arm64-v8a":
        require(entries["libqube.so"]["sha256"] ==
                "586a8f3965775dfbb7d790dab40dd70c7ef140d202c7817f259c675a95cb3958",
                "Unexpected ARM64 JNI digest")
    report = {"host_abi": abi, "guest_arch": "aarch64", "donor_sha256": donor,
              "scope": "native packaging integrity only; not runtime verification", "libraries": []}
    with apk.open("rb") as f:
        report["apk_sha256"] = hashlib.file_digest(f, "sha256").hexdigest()
    failures = []
    with zipfile.ZipFile(apk) as z:
        members = z.namelist()
        for name, item in sorted(entries.items()):
            member = "lib/" + abi + "/" + name
            row = {"entry": member, "expected_sha256": item["sha256"]}
            try:
                require(members.count(member) == 1, "Missing or duplicate APK member")
                info = z.getinfo(member)
                require(info.file_size == item["bytes"], "Packaged library length changed")
                with z.open(info) as f:
                    header = f.read(20)
                    require(header[:6] == b"\x7fELF\x02\x01" and
                            int.from_bytes(header[18:20], "little") == machine,
                            "Packaged library ELF architecture mismatch")
                with z.open(info) as f:
                    digest = hashlib.file_digest(f, "sha256").hexdigest()
                row.update(bytes=info.file_size, sha256=digest,
                           zip_compression=info.compress_type)
                require(digest == item["sha256"], "Packaged library digest changed")
                row["verified"] = True
            except Exception as error:
                row.update(verified=False, error=str(error))
                failures.append(member)
            report["libraries"].append(row)
    report.update(expected=len(entries), verified=len(entries)-len(failures), failures=failures)
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(report, indent=2)+"\n")
    print("PACKAGED_NATIVE_INPUTS_VERIFIED", abi, report["verified"], "/", report["expected"])
    require(not failures, "Native APK verification failed: "+", ".join(failures))

if __name__ == "__main__":
    if len(sys.argv) != 4:
        raise SystemExit("usage: verify-unified-native-apk.py APK STAGING_INVENTORY OUTPUT")
    verify(*map(pathlib.Path, sys.argv[1:]))
