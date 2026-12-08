"""Strict local DOWN/UP and panel continuity evidence; not CarLife latency."""
import json
import math
import statistics
import sys
from pathlib import Path

PHASES = [f"cycle{i}_{state}" for i in range(1,11) for state in ("off","on")]
METRICS = ["rpcMs", "rawFrameMs", "frameworkDispatchMs"]

def summarize(values):
    ordered=sorted(values)
    return dict(n=len(values), min=ordered[0], median=statistics.median(ordered),
                mean=statistics.mean(ordered), max=ordered[-1],
                p95=ordered[math.ceil(.95*len(ordered))-1])

def analyze(windows):
    if not isinstance(windows,list) or [w["phase"] for w in windows]!=PHASES:
        raise ValueError("Missing phase")
    rows=[]
    sequence=0
    display=windows[0]["displayId"]
    if type(display) is not int or display<=0:
        raise ValueError("Invalid display")
    for w in windows:
        expected=1 if w["phase"].endswith("_off") else 2
        if w["displayId"]!=display or w["phoneState"]!=expected or w["childState"]!=2 or w["deviceSecure"] is not False:
            raise ValueError("Display identity or state mismatch")
        if any(type(w[k]) is not bool for k in ("deviceIdle","powerSave")):
            raise ValueError("Missing power state")
        if len(w["samples"])!=25:
            raise ValueError("Incomplete phase")
        for x in w["samples"]:
            sequence+=1
            if any(type(x[k]) is not int or x[k]!=sequence for k in ("sequence","downCount","upCount")) or type(x["cancelCount"]) is not int or x["cancelCount"]!=0:
                raise ValueError("Event count mismatch")
            for k in METRICS:
                v=x[k]
                if type(v) not in (int,float) or not math.isfinite(v) or v<0:
                    raise ValueError("Invalid metric")
            if x["rawFrameMs"]<x["rpcMs"]:
                raise ValueError("Frame observation before RPC completion")
        rows.append(dict(phase=w["phase"],phoneState=w["phoneState"],childState=w["childState"],
                         deviceIdle=w["deviceIdle"],powerSave=w["powerSave"],
                         metrics={k:summarize([x[k] for x in w["samples"]]) for k in METRICS}))
    return dict(schema=2,status="LOCAL_RAW_INPUT_ONLY",tapPairs=sequence,touchEvents=sequence*2,
                panelCycles=10,displayId=display,phases=rows,
                limitations=["25 sequential tap pairs per phase; descriptive nearest-rank p95",
                             "Nonsecure panel off/on only; no secure unlock, no CarLife or physical projection",
                             "No matched HSD comparison or full B07/B11 acceptance"])

def selftest():
    def fixture():
        return [dict(phase=p,displayId=2,phoneState=1 if p.endswith("_off") else 2,childState=2,
                     deviceSecure=False,deviceIdle=False,powerSave=False,
                     samples=[dict(sequence=i*25+j+1,downCount=i*25+j+1,upCount=i*25+j+1,cancelCount=0,
                                   rpcMs=1,rawFrameMs=2,frameworkDispatchMs=0) for j in range(25)])
                for i,p in enumerate(PHASES)]
    assert analyze(fixture())["touchEvents"]==1000
    for k,v in (("downCount",0),("upCount",0),("cancelCount",1),("rawFrameMs",-1),("sequence",0)):
        x=fixture()
        x[0]["samples"][0][k]=v
        try: analyze(x)
        except ValueError: pass
        else: raise AssertionError("Invalid sample accepted")
    for k,v in (("deviceSecure",True),("phoneState",2),("childState",1),("displayId",3)):
        x=fixture()
        x[1 if k=="displayId" else 0][k]=v
        try: analyze(x)
        except ValueError: pass
        else: raise AssertionError("Invalid phase accepted")
    print("PASS 10 local input stress summary assertions")

if __name__=="__main__":
    selftest()
    if len(sys.argv)==3:
        report=analyze(json.loads(Path(sys.argv[1]).read_text()))
        Path(sys.argv[2]).write_text(json.dumps(report,indent=2)+"\n")
        print(json.dumps(report))
    elif len(sys.argv)!=1:
        raise SystemExit("Usage: input.json output.json")
