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
    starts=[]
    exits=[]
    for line in lines:
        stamp=re.match(r"^\[\s*(\d+(?:\.\d+)?)\]",line)
        if not stamp:continue
        timestamp=float(stamp.group(1))
        start=re.search(r"init: \.\.\. started service 'zygote' has pid (\d+)\b",line)
        exit_=re.search(r"init: Untracked process \(pid: (\d+) name: \(system_server\).*?\) exited with status (-?\d+)\b",line)
        if start:starts.append({"seconds":timestamp,"pid":int(start.group(1))})
        if exit_:exits.append({"seconds":timestamp,"pid":int(exit_.group(1)),"status":int(exit_.group(2))})
    recovery=[]
    for kill in after_first:
        # Boot action lines can occur many times in a single framework generation.
        # A new Zygote PID after a kill is independent evidence of framework restart.
        prior=[v for v in starts if v["seconds"]<kill]
        next_start=next((v for v in starts if v["seconds"]>kill),None)
        next_boot=next((v for v in completed if v is not None and next_start and v>next_start["seconds"]),None)
        if prior and next_start and prior[-1]["pid"]!=next_start["pid"]:
            recovery.append({"kill_seconds":kill,"previous_pid":prior[-1]["pid"],
                             "new_pid":next_start["pid"],"restart_seconds":next_start["seconds"],
                             "next_boot_action_seconds":next_boot,
                             "restart_to_boot_action_seconds":round(next_boot-next_start["seconds"],3) if next_boot is not None else None})
    status=("FRAMEWORK_RESTART_AFTER_BOOT_ACTION" if recovery else
            "ZYGOTE_KILLED_AFTER_BOOT_ACTION" if after_first else
            "BOOT_ACTION_WITHOUT_RUNTIME_PROOF" if completed else "BOOT_ACTION_NOT_OBSERVED")
    return {
        "serial_lines":len(lines),
        "boot_completed_action_seconds":completed,
        "zygote_sigkill_seconds":kills,
        "watchdog_trace_seconds":watchdog,
        "memory_error_matches":len(oom),
        "io_error_matches":len(io),
        "zygote_kills_after_first_boot_action":len(after_first),
        "zygote_starts":starts,
        "system_server_exits":exits,
        "framework_recovery_events":recovery,
        "framework_state":status,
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
    def test_run19_framework_restart(self):
        log="\n".join((
            "[ 114.386954][ T1] init: ... started service 'zygote' has pid 516",
            "[ 478.699704][ T767] CPU: 0 UID: 1000 PID: 767 Comm: watchdog",
            "[ 479.165185][ T1] init: processing action (sys.boot_completed=1) from init.rc",
            "[ 483.526928][ T1] init: Untracked process (pid: 1495 name: (system_server) ppid: 1 pgrp: 1495 state: Z) exited with status 0",
            "[ 486.275877][ T1] init: Service 'zygote' (pid 516) received SIGKILL",
            "[ 489.199413][ T1] init: ... started service 'zygote' has pid 1622",
            "[ 581.267726][ T1] init: processing action (sys.boot_completed=1) from init.rc"))
        d=summarize(log)
        self.assertEqual(d["framework_state"],"FRAMEWORK_RESTART_AFTER_BOOT_ACTION")
        self.assertEqual(d["framework_recovery_events"],[{"kill_seconds":486.275877,"previous_pid":516,"new_pid":1622,"restart_seconds":489.199413,"next_boot_action_seconds":581.267726,"restart_to_boot_action_seconds":92.068}])
        self.assertEqual(d["system_server_exits"],[{"seconds":483.526928,"pid":1495,"status":0}])
        self.assertFalse(d["stable_boot_verified"])
    def test_repeated_actions_are_not_restarts(self):
        d=summarize("[ 1.0] init: processing action (sys.boot_completed=1)\n[ 2.0] init: processing action (sys.boot_completed=1)")
        self.assertEqual(d["framework_recovery_events"],[])
        self.assertEqual(d["framework_state"],"BOOT_ACTION_WITHOUT_RUNTIME_PROOF")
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
