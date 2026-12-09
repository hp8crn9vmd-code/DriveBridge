#!/usr/bin/env python3
"""Summarize observed guest events; never equate an init event with a stable boot."""
import re
import sys
import unittest

def summarize(log):
    lines=log.splitlines()
    def events(pattern):
        result=[]
        for line in lines:
            if re.search(pattern,line,re.I):
                stamp=re.match(r"^\[\s*(\d+(?:\.\d+)?)\]",line)
                result.append(float(stamp.group(1)) if stamp else None)
        return result
    completed=events(r"init: processing action \(sys\.boot_completed=1\)")
    kills=events(r"init: Service 'zygote' \(pid \d+\) received SIGKILL")
    watchdog=events(r"\bComm: watchdog\b")
    oom=events(r"Out of memory|oom-kill|lowmemorykiller")
    io=events(r"EXT4-fs error|\bI/O error\b")
    after_first=[v for v in kills if v is not None and completed and completed[0] is not None and v>completed[0]]
    return {
        "serial_lines":len(lines),
        "boot_completed_action_seconds":completed,
        "zygote_sigkill_seconds":kills,
        "watchdog_trace_seconds":watchdog,
        "memory_error_matches":len(oom),
        "io_error_matches":len(io),
        "zygote_kills_after_first_boot_action":len(after_first),
        "boot_action_observed":bool(completed),
        "stable_boot_verified":False,
        "qualification":"Serial action alone cannot prove stable boot, completed setup or app runtime."
    }

class SerialTests(unittest.TestCase):
    def test_complete_then_crash(self):
        d=summarize("[ 100.2][ T1] init: processing action (sys.boot_completed=1) from init.rc\n[ 110.0][ T1] init: Service 'zygote' (pid 32) received SIGKILL\n")
        self.assertEqual(d["boot_completed_action_seconds"],[100.2])
        self.assertEqual(d["zygote_kills_after_first_boot_action"],1)
        self.assertFalse(d["stable_boot_verified"])
    def test_mentions_not_events(self):
        d=summarize("init: parsing property sys.boot_completed=1\ninit: Command 'exec' action=sys.boot_completed=1")
        self.assertFalse(d["boot_action_observed"])
    def test_no_events(self):
        d=summarize("unrelated boot")
        self.assertFalse(d["boot_action_observed"])
        self.assertEqual(d["zygote_sigkill_seconds"],[])
    def test_error_counts(self):
        d=summarize("[ 1.1] Out of memory\n[ 2.0] I/O error")
        self.assertEqual(d["memory_error_matches"],1)
        self.assertEqual(d["io_error_matches"],1)

if __name__=="__main__":
    if sys.argv[1:]==["--self-test"]: unittest.main(argv=[__file__])
    else:
        import pathlib,json
        print(json.dumps(summarize(pathlib.Path(sys.argv[1]).read_text(errors="replace")),indent=2))
