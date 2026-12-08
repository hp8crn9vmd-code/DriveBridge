#!/usr/bin/env python3
"""One preliminary same-runner control/observer pair, not a performance certification."""
import json
import os
import re
import shutil
import statistics
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path("overhead-evidence")
RUNTIME = Path("runtime-evidence")
RESOURCE = Path("replay-evidence/resource-observations.json")

def load():
    try:
        return list(os.getloadavg())
    except OSError:
        return None

def run(mode):
    if mode not in ("control", "observed"):
        raise ValueError("Unknown mode")
    dest = ROOT / mode
    dest.mkdir(parents=True, exist_ok=False)
    assert not RUNTIME.exists(), "Previous runtime evidence was not isolated"
    assert not RESOURCE.exists(), "Previous resource report was not isolated"
    cmd = (["bash", "tools/qa/launcher-integration.sh"] if mode == "control"
           else ["python3", "tools/qa/observe-replay-resources.py"])
    before = load()
    start = time.monotonic_ns()
    rc = subprocess.call(cmd)
    elapsed = (time.monotonic_ns() - start) / 1e6
    after = load()
    if RUNTIME.exists():
        shutil.move(str(RUNTIME), str(dest / "runtime"))
    if RESOURCE.exists():
        shutil.move(str(RESOURCE), str(dest / "resource-observations.json"))
    text = (dest / "runtime/logcat.txt").read_text(errors="replace") if (dest / "runtime/logcat.txt").is_file() else ""
    values = [int(x) for x in re.findall(r"DB APP v1 scope=dashboard_task_placement outcome=SUBMITTED_CONFIRMED taskState=FOREGROUND submissionToObservationMs=(\d+)\b", text)]
    report = {"mode": mode, "exitCode": rc, "elapsedMs": elapsed, "startedMonotonicNs": start,
              "runnerLoadBefore": before, "runnerLoadAfter": after,
              "placementMs": values, "placementMeanMs": statistics.mean(values) if values else None,
              "resourceReportPresent": (dest / "resource-observations.json").is_file()}
    (dest / "trial.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report))
    return rc

def compare():
    a, b = [json.loads((ROOT / m / "trial.json").read_text()) for m in ("control","observed")]
    assert a["exitCode"] == b["exitCode"] == 0
    assert not a["resourceReportPresent"] and b["resourceReportPresent"]
    report = {"scope":"one same-runner ordered pair on separately booted API36 AVDs; exploratory only",
              "order":[t["mode"] for t in sorted((a,b),key=lambda t:t["startedMonotonicNs"])], "control":a, "observed":b,
              "elapsedDifferenceMs": b["elapsedMs"] - a["elapsedMs"],
              "placementMeanDifferenceMs": b["placementMeanMs"] - a["placementMeanMs"] if len(a["placementMs"]) == len(b["placementMs"]) == 4 else None,
              "limitations":["one pair; order, emulator boot state, runner load and scheduling uncontrolled",
                             "elapsed time includes test setup and evidence collection, not app latency",
                             "no overhead attribution, p95, superiority or release claim"]}
    (ROOT / "comparison.json").write_text(json.dumps(report, indent=2) + "\n")
    print(json.dumps(report))
    return 0

if __name__ == "__main__":
    assert len(sys.argv) == 2
    sys.exit(compare() if sys.argv[1] == "compare" else run(sys.argv[1]))
