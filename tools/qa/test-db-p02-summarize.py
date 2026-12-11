#!/usr/bin/env python3
"""Self-check for db-p02-summarize.py using synthetic schema v1 lines (no real measurements)."""
import importlib.util
import os
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("summ", os.path.join(HERE, "db-p02-summarize.py"))
summ = importlib.util.module_from_spec(spec)
spec.loader.exec_module(summ)

KEYS = ["v", "scenario", "session", "slot", "metric", "unit", "stage", "status", "unavailable", "startNs",
        "endNs", "end", "count", "rejectedOutOfOrder", "rejectedNegative", "retained", "sum", "min", "max",
        "p50", "p50Unavailable", "p95", "p95Unavailable"]


def line(**kw):
    base = dict(v=1, scenario="FIELD", session=0, slot=None, metric="TOUCH_TO_NEXT_WRITE", unit="NANOSECONDS",
                stage="TRANSPORT", status="MEASURED", unavailable=None, startNs=0, endNs=1, end="ELAPSED",
                count=0, rejectedOutOfOrder=0, rejectedNegative=0, retained=0, sum=0, min=None, max=None,
                p50=None, p50Unavailable=None, p95=None, p95Unavailable=None)
    base.update(kw)
    parts = []
    for k in KEYS:
        v = base[k]
        parts.append('"%s":%s' % (k, "null" if v is None else (v if isinstance(v, int) else '"%s"' % v)))
    return "{" + ",".join(parts) + "}"


def main():
    rows = [
        line(count=20, sum=400_000_000, min=5_000_000, max=60_000_000, p50=18_000_000, p95=50_000_000),
        line(count=10, sum=150_000_000, min=4_000_000, max=90_000_000, p50=12_000_000,
             p95Unavailable="INSUFFICIENT_SAMPLES", rejectedOutOfOrder=2, end="SESSION_CLOSED"),
        line(metric="VIDEO_FRAMES_DROPPED", unit="COUNT", stage="ENCODER", count=300, sum=3, min=0, max=1),
        line(metric="VIDEO_WRITE_INTERVAL", count=30, sum=1_000_000_000, min=30_000_000, max=40_000_000),
        line(metric="PROCESS_RSS", unit="KIBIBYTES", stage="PROCESS", status="UNAVAILABLE",
             unavailable="NOT_SUPPORTED", startNs=None, endNs=None, sum=None, end="SESSION_CLOSED"),
        line(session=1, count=1, sum=7, min=7, max=7),
        '{"pkg":"com.example.private"}',
        "not json",
    ]
    with tempfile.NamedTemporaryFile("w", suffix=".jsonl", delete=False) as f:
        f.write("\n".join(rows) + "\n")
        path = f.name
    try:
        loaded, rejected = summ.load([path])
        assert rejected == 2, rejected
        entries = {(e["session"], e["metric"]): e for e in summ.summarize(loaded)}
        t = entries[(0, "TOUCH_TO_NEXT_WRITE")]
        assert (t["windows"], t["count"], t["sum"]) == (2, 30, 550_000_000), t
        assert (t["min"], t["max"]) == (4_000_000, 90_000_000), t
        assert t["maxWindowP95"] == 50_000_000 and t["medianWindowP50"] == 12_000_000, t
        assert t["rejectedOutOfOrder"] == 2
        assert entries[(0, "VIDEO_FRAMES_DROPPED")]["events"] == "3 of 300"
        assert abs(entries[(0, "VIDEO_WRITE_INTERVAL")]["writesPerSecond"] - 30.0) < 1e-9
        rss = entries[(0, "PROCESS_RSS")]
        assert rss["unavailable"] == "NOT_SUPPORTED" and rss["count"] == 0 and rss["sum"] is None
        only1 = summ.summarize(loaded, sessions={1})
        assert len(only1) == 1 and only1[0]["session"] == 1
        text = summ.render(summ.summarize(loaded), rejected)
        assert "example" not in text and "Lines ignored (not schema v1 format): 2" in text
        print("db-p02-summarize self-check: PASS")
    finally:
        os.unlink(path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
