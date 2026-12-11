#!/usr/bin/env python3
"""Summarize DriveBridge DB-P02 measurement exports (schema v1 JSON lines).

Usage: db-p02-summarize.py [--sessions 3,4] EXPORT.jsonl [...]

Input is the file shared from Settings -> Help -> "Share performance measurements".
Every line is re-checked against the app's fixed line format; anything else is
counted and ignored. Output is a Markdown table per session and metric.

Only exact aggregates are combined across windows: count, sum, min, max, rejections.
Percentiles cannot be merged from window summaries, so the table shows the
median of the window p50 values and the largest window p95 ("max window p95"),
labelled as such. Nothing is estimated; unavailable metrics keep their reason.
"""
import json
import re
import sys
from collections import OrderedDict

LINE = re.compile(r'\{("[A-Za-z0-9]+":("[A-Z0-9_]+"|-?\d+|null),)*("[A-Za-z0-9]+":("[A-Z0-9_]+"|-?\d+|null))\}')
SCHEMA_VERSION = 1


def load(paths):
    rows, rejected = [], 0
    for path in paths:
        with open(path, encoding="ascii", errors="replace") as handle:
            for raw in handle:
                line = raw.rstrip("\n")
                if not line:
                    continue
                if not LINE.fullmatch(line):
                    rejected += 1
                    continue
                row = json.loads(line)
                if row.get("v") != SCHEMA_VERSION:
                    rejected += 1
                    continue
                rows.append(row)
    return rows, rejected


def fmt(value, unit):
    if value is None:
        return "–"
    if unit == "NANOSECONDS":
        return f"{value / 1e6:.3f} ms"
    if unit == "KIBIBYTES":
        return f"{value / 1024:.1f} MiB"
    return str(value)


def median(values):
    ordered = sorted(values)
    return ordered[(len(ordered) - 1) // 2] if ordered else None  # lower median, no interpolation


def summarize(rows, sessions=None):
    groups = OrderedDict()
    for row in rows:
        if sessions is not None and row["session"] not in sessions:
            continue
        key = (row["session"], row["scenario"], row["metric"], row["slot"])
        groups.setdefault(key, []).append(row)
    out = []
    for (session, scenario, metric, slot), items in groups.items():
        unit = items[0]["unit"]
        measured = [r for r in items if r["status"] == "MEASURED"]
        unavailable = sorted({r["unavailable"] for r in items if r["status"] == "UNAVAILABLE"})
        count = sum(r["count"] for r in measured)
        sums = [r["sum"] for r in measured]
        total = None if (not measured or any(s is None for s in sums)) else sum(sums)
        mins = [r["min"] for r in measured if r["min"] is not None]
        maxs = [r["max"] for r in measured if r["max"] is not None]
        p50s = [r["p50"] for r in measured if r["p50"] is not None]
        p95s = [r["p95"] for r in measured if r["p95"] is not None]
        entry = OrderedDict(
            session=session, scenario=scenario, metric=metric, slot=slot, unit=unit,
            windows=len(measured), count=count, sum=total,
            mean=(total / count) if (total is not None and count) else None,
            min=min(mins) if mins else None, max=max(maxs) if maxs else None,
            medianWindowP50=median(p50s), maxWindowP95=max(p95s) if p95s else None,
            rejectedOutOfOrder=sum(r["rejectedOutOfOrder"] for r in items),
            rejectedNegative=sum(r["rejectedNegative"] for r in items),
            unavailable=",".join(unavailable) if unavailable and not measured else "",
        )
        if metric == "VIDEO_WRITE_INTERVAL" and total:
            entry["writesPerSecond"] = count / (total / 1e9)
        if metric in ("VIDEO_FRAMES_DROPPED", "INPUT_ERRORS") and total is not None:
            entry["events"] = f"{total} of {count}"
        out.append(entry)
    return out


def render(entries, rejected):
    lines = [
        "| Session | Scenario | Metric | Windows | Count | Mean | Min | Median window p50 | Max window p95 | Max | Notes |",
        "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |",
    ]
    for e in entries:
        u = e["unit"]
        notes = []
        if e["unavailable"]:
            notes.append("unavailable: " + e["unavailable"])
        if "writesPerSecond" in e:
            notes.append(f"{e['writesPerSecond']:.2f} writes/s")
        if "events" in e:
            notes.append(e["events"])
        if e["rejectedOutOfOrder"] or e["rejectedNegative"]:
            notes.append(f"rejected {e['rejectedOutOfOrder']} out-of-order, {e['rejectedNegative']} negative")
        mean = None if e["mean"] is None else round(e["mean"])
        lines.append("| {} | {} | {}{} | {} | {} | {} | {} | {} | {} | {} | {} |".format(
            e["session"], e["scenario"], e["metric"], "" if e["slot"] is None else f"[{e['slot']}]",
            e["windows"], e["count"], fmt(mean, u), fmt(e["min"], u), fmt(e["medianWindowP50"], u),
            fmt(e["maxWindowP95"], u), fmt(e["max"], u), "; ".join(notes)))
    lines.append("")
    lines.append(f"Lines ignored (not schema v{SCHEMA_VERSION} format): {rejected}")
    return "\n".join(lines)


def main(argv):
    sessions = None
    args = list(argv)
    if args[:1] == ["--sessions"]:
        sessions = {int(x) for x in args[1].split(",") if x}
        args = args[2:]
    if not args:
        print(__doc__.strip(), file=sys.stderr)
        return 2
    rows, rejected = load(args)
    print(render(summarize(rows, sessions), rejected))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
