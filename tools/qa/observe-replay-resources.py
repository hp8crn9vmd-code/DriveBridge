#!/usr/bin/env python3
"""External, lab-only resource observation during the existing split/reconnect fixture.
Not a production telemetry test, CPU benchmark or proof of transport performance.
"""
import json
import re
import subprocess
import sys
import threading
import time
from pathlib import Path

PACKAGES = {"host": "com.headswap.desk", "launcher": "com.drivebridge.launcher"}
OUT = Path("replay-evidence/resource-observations.json")
INTERVAL = 5.0

def adb(*args):
    try:
        r = subprocess.run(["adb", "shell", *args], capture_output=True, text=True, timeout=8)
        return r.stdout.strip() if r.returncode == 0 else ""
    except (OSError, subprocess.TimeoutExpired):
        return ""

def pid_for(package):
    p = adb("pidof", package)
    return p if re.fullmatch(r"[1-9][0-9]*", p) else None

def memory(text):
    # Android meminfo app summary explicitly labels KiB totals.
    p = re.search(r"\bTOTAL PSS:\s*(\d+)\b", text)
    r = re.search(r"\bTOTAL RSS:\s*(\d+)\b", text)
    return {"pssKiB": int(p.group(1)) if p else None,
            "rssKiB": int(r.group(1)) if r else None}

def proc_stat(text, pid):
    # comm may contain spaces; split after the last closing parenthesis.
    head, sep, tail = text.rpartition(")")
    if not sep or not head.startswith(pid + " ("):
        return None
    a = tail.split()
    try:
        # tail begins at field 3 (state); fields 14,15,22 are CPU ticks/start time.
        ticks, start = int(a[11]) + int(a[12]), int(a[19])
        return (ticks, start) if ticks >= 0 and start >= 0 else None
    except (IndexError, ValueError):
        return None

def selftest():
    assert memory("TOTAL PSS: 1234 TOTAL RSS: 5678") == {"pssKiB":1234,"rssKiB":5678}
    assert memory("TOTAL PSS: 0") == {"pssKiB":0,"rssKiB":None}
    assert memory("permission denied") == {"pssKiB":None,"rssKiB":None}
    fields = ["S"] + ["0"] * 19
    fields[11],fields[12],fields[19] = "12","8","99"
    assert proc_stat("123 (test name) "+" ".join(fields), "123") == (20,99)
    assert proc_stat("permission denied", "123") is None
    assert proc_stat("123 (test) "+" ".join(fields), "124") is None

def main():
    selftest()
    start = time.monotonic()
    stop = threading.Event()
    samples = []
    last = {}
    clk = adb("getconf", "CLK_TCK")
    hz = int(clk) if clk.isdigit() and 0 < int(clk) <= 100000 else None

    def observe():
        while not stop.is_set():
            for slot, package in PACKAGES.items():
                if stop.is_set():
                    break
                t0 = time.monotonic()
                pid = pid_for(package)
                row = {"slot":slot, "elapsedMs":round((t0-start)*1000),
                       "pssKiB":None,"rssKiB":None,"cpuPercentOfOneCore":None,
                       "cpuWindowMs":None,"memoryStatus":"PROCESS_UNAVAILABLE",
                       "cpuStatus":"NOT_OBSERVED"}
                if pid:
                    before = proc_stat(adb("cat", "/proc/"+pid+"/stat"), pid) if hz else None
                    row.update(memory(adb("dumpsys", "meminfo", "-s", pid)))
                    after = proc_stat(adb("cat", "/proc/"+pid+"/stat"), pid) if hz else None
                    now = time.monotonic()
                    same_pid = pid_for(package) == pid
                    same_start = not (before and after) or before[1] == after[1]
                    if not same_pid or not same_start:
                        row.update(pssKiB=None,rssKiB=None,memoryStatus="PROCESS_CHANGED",cpuStatus="PROCESS_CHANGED")
                        last.pop(slot,None)
                    else:
                        row["memoryStatus"] = "MEASURED" if row["pssKiB"] is not None and row["rssKiB"] is not None else "PARTIAL_OR_UNAVAILABLE"
                        if hz and after:
                            prior = last.get(slot)
                            if prior and prior[0] == pid and prior[1] == after[1] and now > prior[3] and after[0] >= prior[2]:
                                row["cpuPercentOfOneCore"] = round(100*(after[0]-prior[2])/hz/(now-prior[3]),3)
                                row["cpuWindowMs"] = round((now-prior[3])*1000)
                                row["cpuStatus"] = "MEASURED"
                            else:
                                row["cpuStatus"] = "FIRST_OR_RESTARTED_SAMPLE"
                            last[slot]=(pid,after[1],after[0],now)
                        else:
                            last.pop(slot,None)
                            row["cpuStatus"]="PROC_OR_CLOCK_UNAVAILABLE"
                else:
                    last.pop(slot,None)
                row["collectionMs"]=round((time.monotonic()-t0)*1000)
                samples.append(row)
            stop.wait(INTERVAL)

    thread = threading.Thread(target=observe, daemon=True)
    thread.start()
    try:
        rc = subprocess.call(["bash","tools/qa/launcher-integration.sh"])
    finally:
        stop.set()
        thread.join()
        counts={slot:{k:sum(s[k] is not None for s in samples if s["slot"]==slot)
                      for k in ("pssKiB","rssKiB","cpuPercentOfOneCore")} for slot in PACKAGES}
        report={"schema":1,"scope":"external ADB process observations during local API36 split/reconnect; collection adds unmeasured overhead; not BridgeService telemetry or HSD benchmark",
                "intervalDelayMs":5000,"clockTicksPerSecond":hz,"counts":counts,"samples":samples}
        OUT.parent.mkdir(parents=True,exist_ok=True)
        OUT.write_text(json.dumps(report,indent=2)+"\n")
        print(json.dumps({"scope":report["scope"],"counts":counts}))
    if rc:
        return rc
    # Distinguish an observation failure from a successful functional replay.
    return 0 if all(counts[s]["pssKiB"] > 0 for s in PACKAGES) else 2

if __name__ == "__main__":
    if sys.argv[1:] == ["--selftest"]:
        selftest()
        print("6 parser assertions passed")
    else:
        sys.exit(main())
