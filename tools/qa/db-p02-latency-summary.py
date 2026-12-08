"""Summarize the existing synthetic VDM fixture, not CarLife or photon latency."""
import json
import math
import statistics
import sys
from pathlib import Path

PHASES = ["awake", "locked0s", "locked30s", "locked60s", "locked120s", "locked180s"]
METRICS = ["rpcMs", "rawFrameMs", "frameworkDispatchMs"]

def summarize(samples):
    ordered = sorted(samples)
    n = len(ordered)
    return {"n": n, "min": ordered[0], "median": statistics.median(ordered),
            "mean": statistics.mean(ordered), "max": ordered[-1],
            "p95": ordered[math.ceil(.95*n)-1] if n >= 20 else None}

def analyze(windows):
    if not isinstance(windows,list) or [w["phase"] for w in windows] != PHASES:
        raise ValueError("Missing or unexpected phase")
    rows=[]
    sequence=0
    for w in windows:
        if w["childState"] != 2 or w["phoneState"] != (2 if w["phase"] == "awake" else 1):
            raise ValueError("Display state mismatch")
        if not isinstance(w["deviceIdle"],bool) or not isinstance(w["powerSave"],bool):
            raise ValueError("Missing power state")
        if len(w["samples"]) != 12:
            raise ValueError("Incomplete phase")
        for x in w["samples"]:
            sequence+=1
            if x["sequence"] != sequence:
                raise ValueError("Sequence mismatch")
            for k in METRICS:
                v=x[k]
                if isinstance(v,bool) or not isinstance(v,(int,float)) or not math.isfinite(v) or v<0:
                    raise ValueError("Invalid or missing measurement")
            if x["rawFrameMs"] < x["rpcMs"]:
                raise ValueError("Raw observation predates RPC completion")
        rows.append({"phase":w["phase"],"deviceIdle":w["deviceIdle"],"powerSave":w["powerSave"],
                     "phoneState":w["phoneState"],"childState":w["childState"],
                     "metrics":{k:summarize([x[k] for x in w["samples"]]) for k in METRICS}})
    return {"schema":1,"status":"LOCAL_RAW_INPUT_ONLY","n":sequence,"phases":rows,
            "limitations":["12 samples per phase: no phase p95; phases not pooled",
                           "ImageReader observation includes polling delay; not physical display or H264/CarLife",
                           "RPC includes DOWN/UP; framework dispatch age is a different metric",
                           "No HSD comparison; not B07 1000-event acceptance"],
            "touchToWireMs":None,"touchToPhotonMs":None,"hsdComparison":None}

def selftest():
    assert summarize([1,2,3,4])["median"]==2.5
    assert summarize(list(range(12)))["p95"] is None
    assert summarize(list(range(1,21)))["p95"]==19
    assert summarize([0])["min"]==0
    def fixture():
        return [{"phase":p,"childState":2,"phoneState":2 if i==0 else 1,"deviceIdle":False,"powerSave":False,
                 "samples":[{"sequence":i*12+j+1,"rpcMs":1,"rawFrameMs":2,"frameworkDispatchMs":0} for j in range(12)]} for i,p in enumerate(PHASES)]
    assert analyze(fixture())["n"]==72
    for kind in range(5):
        x=fixture()
        if kind==0: x.pop()
        if kind==1: x[0]["samples"].pop()
        if kind==2: x[1]["phoneState"]=2
        if kind==3: x[0]["samples"][0]["rawFrameMs"]=-1
        if kind==4: x[0]["samples"][0]["sequence"]=3
        try: analyze(x)
        except ValueError: pass
        else: raise AssertionError("Negative control accepted")
    print("PASS 10 latency summary assertions")

if __name__=="__main__":
    selftest()
    if len(sys.argv)==3:
        report=analyze(json.loads(Path(sys.argv[1]).read_text()))
        Path(sys.argv[2]).write_text(json.dumps(report,indent=2)+"\n")
        print(json.dumps(report))
    elif len(sys.argv)!=1:
        raise SystemExit("Usage: input.json output.json")
