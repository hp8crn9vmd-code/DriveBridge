#!/usr/bin/env python3
"""Resolve the one unavailable artifact through its already verified Gradle module descriptor."""
import hashlib
import json
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path

BASE = "https://repo.maven.apache.org/maven2/com/flyfishxu/kadb-android/2.1.5/"
MODULE = "com.flyfishxu:kadb-android:2.1.5:kadb-android-2.1.5.module"
ARTIFACT = "com.flyfishxu:kadb-android:2.1.5:kadb.aar"
MODULE_SHA = "260471a6e5c9d10e6893bf4e39ac6b889708ec9a4b7bb6fc3dc4331e6f726d16"
ARTIFACT_SHA = "2a562bf75c64aff848ed4f6daec523248b8b117f0fc1f53935581a1856382862"


def get(url, limit):
    with urllib.request.urlopen(url, timeout=60) as response:
        data = response.read(limit + 1)
    if len(data) > limit:
        raise ValueError("Resource exceeds verification budget")
    return data


report_path, output = map(Path, sys.argv[1:3])
report = json.loads(report_path.read_text())
assert report["counts"] == {"MATCH": 480, "MISMATCH": 0, "UNAVAILABLE": 1}
rows = report["entries"]
assert len(rows) == 481 and len({r["coordinate"] for r in rows}) == 481
module = next(r for r in rows if r["coordinate"] == MODULE)
pending = next(r for r in rows if r["coordinate"] == ARTIFACT)
assert module["status"] == "MATCH" and module["expected"] == module["actual"] == MODULE_SHA
assert pending["status"] == "UNAVAILABLE" and pending["expected"] == ARTIFACT_SHA
output.mkdir(parents=True, exist_ok=True)
raw = get(BASE + "kadb-android-2.1.5.module", 2 * 1024 * 1024)
assert hashlib.sha256(raw).hexdigest() == MODULE_SHA
# The exact descriptor is bound to the requested publication by its pinned
# HTTPS URL and independently matched SHA-256, not by a guessed internal name.
(output / "kadb-android-2.1.5.module").write_bytes(raw)
descriptor = json.loads(raw)
component = descriptor["component"]
assert isinstance(component, dict)
assert all(isinstance(component.get(k), str) and component[k] for k in ("group", "module", "version"))
print("Verified descriptor internal identity:", json.dumps(component, sort_keys=True), flush=True)
all_files = [f for variant in descriptor["variants"] for f in variant.get("files", [])]
print("Verified descriptor file entries:", json.dumps(all_files, sort_keys=True), flush=True)
# Prefer the logical Gradle artifact name. A differently named entry is
# admissible only if the verified descriptor itself pins the expected digest.
files = [f for f in all_files if f.get("name") == "kadb.aar"]
if not files:
    files = [f for f in all_files if f.get("sha256", "").lower() == ARTIFACT_SHA]
assert files, "Verified descriptor contains neither the logical name nor expected artifact digest"
urls = {f["url"] for f in files}
assert len(urls) == 1, "Ambiguous module artifact URL"
relative = urls.pop()
assert re.fullmatch(r"[A-Za-z0-9_.+-]+\.aar", relative) and relative not in (".", "..")
for file in files:
    if "sha256" in file:
        assert file["sha256"].lower() == ARTIFACT_SHA
url = urllib.parse.urljoin(BASE, relative)
assert url.startswith(BASE)
print("Verified module artifact URL:", url)
data = get(url, 100 * 1024 * 1024)
actual = hashlib.sha256(data).hexdigest()
assert actual == ARTIFACT_SHA, f"Published artifact mismatch: {actual}"
for file in files:
    if "size" in file:
        assert file["size"] == len(data)
pending.update(status="MATCH", actual=actual, source=url,
               method="refetched-bytes-via-verified-module-descriptor",
               bytes=len(data), descriptor_sha256=MODULE_SHA,
               descriptor_component=component)
pending.pop("errors", None)
report["counts"] = {"MATCH": 481, "MISMATCH": 0, "UNAVAILABLE": 0}
report["scope"] = "Repository digest/byte consistency, including Gradle module artifact alias; not maintainer signature or license approval."
output.mkdir(parents=True, exist_ok=True)
(output / "report.json").write_text(json.dumps(report, indent=2) + "\n")
(output / "kadb-android-2.1.5.module").write_bytes(raw)
print(json.dumps({k:v for k,v in report.items() if k != "entries"}))
