#!/usr/bin/env python3
"""PX-02 paired field comparison of DriveBridge and HSD CarLife session logs.

Both applications write the same log lineage (HSD in Russian, DriveBridge in English). This tool
applies one fixed metric definition to both, splits logs into sessions, and compares two arms only
when their declared context matches. It prints aggregates only; raw log lines, device serials and
addresses are never written to the output.

Usage:
  field_compare.py summarize LOG...
  field_compare.py compare --a NAME=LOG[,LOG...] --b NAME=LOG[,LOG...] [--json OUT]

Metric definitions (phone side, from the application's own log):
  first_video_ms   session start line -> first TX VIDEO_DATA line
  fps              per statistics window: delta(sent frames) / delta(time) between consecutive
                   cumulative "sent frames" lines of the same session
  capture_to_wire  captureToWireMs values from DESKTOP AV lines
  input_queue_ms   mean queueMs from DESKTOP INPUT lines (application-reported mean per line)
  dropped_frames   last cumulative dropped/сброшено counter in the session
Touch-to-photon is NOT derivable from these logs (video packets are logged as a sample);
it is measured with the camera procedure in docs/engineering/PX-02_FIELD_PROTOCOL.md.
"""
import argparse
import json
import math
import re
import statistics
import sys

TS = re.compile(r"^(\d\d):(\d\d):(\d\d)\.(\d{3}) (.*)$")
START = re.compile(r"^(?:сессия: старт|session: start)\s*$")
TRANSPORT = re.compile(r'^(?:сессия: транспорт|session: transport)=(\S+).*?manufacturer="([^"]*)".*?model="([^"]*)"')
ENC_INIT = re.compile(r"^RX CMD 0x[0-9a-fA-F]+ VIDEO_ENCODER_INIT len=\d+ \{width=(\d+) height=(\d+) frameRate=(\d+)\}")
ENC_DONE = re.compile(r"^TX CMD 0x[0-9a-fA-F]+ VIDEO_ENCODER_INIT_DONE len=\d+ \{width=(\d+) height=(\d+) frameRate=(\d+)\}")
VIDEO_DATA = re.compile(r"^TX VIDEO 0x[0-9a-fA-F]+ VIDEO_DATA\b")
SENT = re.compile(r"^(?:видео: отправлено кадров|video: sent frames)=(\d+) \((?:ключевых|keyframes)=(\d+)\) (?:байт|bytes)=(\d+)"
                  r".*?(?:сброшено|dropped)=(\d+)")
AV = re.compile(r"^DESKTOP AV: .*?\bcaptureToWireMs=(-?\d+)")
INPUT = re.compile(r"^DESKTOP INPUT [\w-]+: generation=\d+ count=(\d+) errors=(\d+) queueMs=([\d.]+)/max([\d.]+)")
TOUCH = re.compile(r"^RX TOUCH 0x[0-9a-fA-F]+ TOUCH_ACTION\b")
DAY_MS = 86_400_000


class Session:
    def __init__(self, start_ms):
        self.start_ms = start_ms
        self.transport = None
        self.receiver = None
        self.requested = None
        self.applied = None
        self.first_video_ms = None
        self.counters = []          # (t_ms, frames, keyframes, bytes, dropped)
        self.capture_to_wire = []
        self.input_queue = []
        self.input_events = 0
        self.input_errors = 0
        self.touches = 0

    def context(self):
        return {"transport": self.transport, "receiver": self.receiver,
                "requested": self.requested, "applied": self.applied}

    def fps_windows(self):
        out = []
        for (t0, f0, *_), (t1, f1, *_) in zip(self.counters, self.counters[1:]):
            if t1 > t0 and f1 >= f0:
                out.append((f1 - f0) * 1000.0 / (t1 - t0))
        return out

    def summary(self):
        last = self.counters[-1] if self.counters else None
        dur = (last[0] - self.counters[0][0]) if len(self.counters) > 1 else None
        return {
            "context": self.context(),
            "first_video_ms": self.first_video_ms,
            "fps_windows": [round(x, 3) for x in self.fps_windows()],
            "frames": last[1] if last else None,
            "keyframes": last[2] if last else None,
            "mean_kbps": round(8 * (last[3] - self.counters[0][3]) / dur, 1) if dur else None,
            "dropped_frames": last[4] if last else None,
            "capture_to_wire_ms": self.capture_to_wire,
            "input_queue_ms": self.input_queue,
            "input_events": self.input_events,
            "input_errors": self.input_errors,
            "touch_actions": self.touches,
        }


def parse(path):
    """Returns the sessions in one log file. Timestamps roll over at midnight."""
    sessions, cur, prev, base = [], None, None, 0
    with open(path, encoding="utf-8", errors="replace") as fh:
        for raw in fh:
            m = TS.match(raw.rstrip("\n"))
            if not m:
                continue
            h, mi, s, ms, body = int(m[1]), int(m[2]), int(m[3]), int(m[4]), m[5]
            t = base + ((h * 60 + mi) * 60 + s) * 1000 + ms
            if prev is not None and t < prev - 6 * 3600_000:
                base += DAY_MS
                t += DAY_MS
            prev = t
            if START.match(body):
                cur = Session(t)
                sessions.append(cur)
                continue
            if cur is None:
                continue
            if (g := TRANSPORT.match(body)):
                cur.transport, cur.receiver = g[1], f"{g[2]}/{g[3]}"
            elif (g := ENC_INIT.match(body)):
                cur.requested = f"{g[1]}x{g[2]}@{g[3]}"
            elif (g := ENC_DONE.match(body)):
                cur.applied = f"{g[1]}x{g[2]}@{g[3]}"
            elif VIDEO_DATA.match(body):
                if cur.first_video_ms is None:
                    cur.first_video_ms = t - cur.start_ms
            elif (g := SENT.match(body)):
                cur.counters.append((t, int(g[1]), int(g[2]), int(g[3]), int(g[4])))
            elif (g := AV.match(body)):
                cur.capture_to_wire.append(int(g[1]))
            elif (g := INPUT.match(body)):
                cur.input_events += int(g[1])
                cur.input_errors += int(g[2])
                cur.input_queue.append(float(g[3]))
            elif TOUCH.match(body):
                cur.touches += 1
    return sessions


def quantile(values, q):
    """Nearest-rank quantile; None when there are no values."""
    if not values:
        return None
    v = sorted(values)
    return v[max(0, math.ceil(q * len(v)) - 1)]


def describe(values, min_p95=20):
    if not values:
        return {"n": 0}
    out = {"n": len(values), "p50": quantile(values, .5), "mean": round(statistics.fmean(values), 3),
           "min": min(values), "max": max(values)}
    out["p5"] = quantile(values, .05) if len(values) >= min_p95 else None
    out["p95"] = quantile(values, .95) if len(values) >= min_p95 else None
    return out


def arm(spec):
    name, _, files = spec.partition("=")
    if not files:
        raise SystemExit(f"Arm must be NAME=LOG[,LOG]: {spec}")
    sessions = [s for f in files.split(",") for s in parse(f) if s.first_video_ms is not None]
    return name, sessions


def aggregate(sessions):
    return {
        "sessions": len(sessions),
        "first_video_ms": describe([s.first_video_ms for s in sessions]),
        "fps": describe([x for s in sessions for x in s.fps_windows()]),
        "capture_to_wire_ms": describe([x for s in sessions for x in s.capture_to_wire]),
        "input_queue_ms": describe([x for s in sessions for x in s.input_queue]),
        "dropped_frames_total": sum(s.counters[-1][4] for s in sessions if s.counters),
        "input_errors_total": sum(s.input_errors for s in sessions),
    }


def compare(a_spec, b_spec, min_runs=10):
    (an, a), (bn, b) = arm(a_spec), arm(b_spec)
    contexts = {json.dumps(s.context(), sort_keys=True) for s in a + b}
    report = {"arms": {an: aggregate(a), bn: aggregate(b)},
              "contexts": [json.loads(c) for c in sorted(contexts)], "comparable": True, "reasons": []}
    if len(contexts) != 1:
        report["comparable"] = False
        report["reasons"].append("Declared context differs between or within arms (transport, receiver, requested or applied video).")
    for name, s in ((an, a), (bn, b)):
        if len(s) < min_runs:
            report["comparable"] = False
            report["reasons"].append(f"{name}: {len(s)} sessions with video; at least {min_runs} required.")
    return report


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = p.add_subparsers(dest="cmd", required=True)
    s = sub.add_parser("summarize")
    s.add_argument("logs", nargs="+")
    c = sub.add_parser("compare")
    c.add_argument("--a", required=True)
    c.add_argument("--b", required=True)
    c.add_argument("--min-runs", type=int, default=10)
    c.add_argument("--json")
    args = p.parse_args(argv)
    if args.cmd == "summarize":
        out = [s.summary() for f in args.logs for s in parse(f)]
    else:
        out = compare(args.a, args.b, args.min_runs)
        if args.json:
            with open(args.json, "w", encoding="utf-8") as fh:
                json.dump(out, fh, indent=2, ensure_ascii=False)
    json.dump(out, sys.stdout, indent=2, ensure_ascii=False)
    print()
    return 0 if args.cmd == "summarize" or out["comparable"] else 2


if __name__ == "__main__":
    sys.exit(main())
