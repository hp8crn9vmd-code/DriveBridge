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
    # A start request alone may merely refer to an existing service. Count only
    # confirmed new Zygote PIDs, and correlate them with an exact SIGKILL event.
    def process_events(pattern):
        result=[]
        for line in lines:
            match=re.search(pattern,line,re.I)
            stamp=re.match(r"^\[\s*(\d+(?:\.\d+)?)\]",line)
            if match and stamp:
                result.append({"pid":int(match.group(1)),"seconds":float(stamp.group(1))})
        return result
    starts=process_events(r"init: \.\.\. started service 'zygote' has pid (\d+)\b")
    killed=process_events(r"init: Service 'zygote' \(pid (\d+)\) received SIGKILL")
    exits=process_events(r"init: Untracked process \(pid: (\d+) name: \(system_server\).*?\) exited with status \d+")
    restarts=[]
    for death in killed:
        later=next((start for start in starts
                    if start["seconds"]>death["seconds"] and start["pid"]!=death["pid"]),None)
        if later:
            restarts.append({"old_pid":death["pid"],"new_pid":later["pid"],
                             "killed_seconds":death["seconds"],"new_start_seconds":later["seconds"],
                             "restart_delay_seconds":round(later["seconds"]-death["seconds"],6)})
    # Correlate actual watchdog CPU backtraces and later Zygote deaths,
    # not SELinux audit mentions. A time association is not a causal proof.
    traces=process_events(r"\bPID: (\d+) Comm: watchdog\b")
    correlations=[]
    for death in killed:
        preceding=[t for t in traces if 0<=death["seconds"]-t["seconds"]<=15]
        if preceding:
            trace=max(preceding,key=lambda t:t["seconds"])
            correlations.append({"zygote_pid":death["pid"],"watchdog_pid":trace["pid"],
                "watchdog_seconds":trace["seconds"],"death_seconds":death["seconds"],
                "delay_seconds":round(death["seconds"]-trace["seconds"],6)})
    from collections import Counter
    lazy_failures=Counter()
    for line in lines:
        match=re.search(r"Tried to start aidl service (.*?) as a lazy service, but was unable",line)
        if match:lazy_failures[match.group(1)]+=1
    trace_only=events(r"\bComm: watchdog\b")
    denials=events(r"avc:.*denied.*comm=\"watchdog\"")
    if len(restarts)>=2:
        state="REPEATED_FRAMEWORK_RESTARTS"
    elif restarts:
        state="FRAMEWORK_RESTART_OBSERVED"
    elif killed or exits:
        state="FRAMEWORK_EXIT_OBSERVED"
    elif completed:
        state="BOOT_ACTION_ONLY"
    else:
        state="BOOT_NOT_CONFIRMED"
    return {
        "serial_lines":len(lines),
        "framework_state":state,
        "zygote_process_starts":starts,
        "zygote_killed_processes":killed,
        "confirmed_framework_restarts":restarts,
        "system_server_exit_events":exits,
        "watchdog_access_denial_count":len(denials),
        "watchdog_kernel_trace_count":len(trace_only),
        "watchdog_trace_before_zygote_death":correlations,
        "watchdog_correlation_window_seconds":15,
        "lazy_aidl_service_start_failure_counts":dict(lazy_failures),
        "causal_qualification":"Watchdog traces preceding SIGKILL and unavailable services are observations, not a verified blocked thread or root cause.",
        "cause_verified":False,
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
    def test_actual_unified_run5_event_sequence(self):
        # Exact event forms observed in artifact 16306495435. No artificial boot pass.
        log="\n".join([
            "[ 120.670098][ T1] init: ... started service 'zygote' has pid 495",
            "[ 128.827330][ T1] init: service 'zygote' requested start, but it is already running (flags: 4, pid: 495, started 8207ms ago)",
            "[ 264.381225][ T1] init: Service 'zygote' (pid 495) received SIGKILL",
            "[ 265.607879][ T1] init: ... started service 'zygote' has pid 1095",
            "[ 424.481718][ T1] init: Service 'zygote' (pid 1095) received SIGKILL",
            "[ 425.990559][ T1] init: ... started service 'zygote' has pid 1522",
            "[ 940.711240][ T1] init: Untracked process (pid: 2207 name: (system_server) ppid: 1 pgrp: 2207 state: Z) exited with status 0",
            "[ 947.148262][ T1] init: Service 'zygote' (pid 1522) received SIGKILL",
            "[ 950.436528][ T1] init: ... started service 'zygote' has pid 2233",
        ])
        d=summarize(log)
        self.assertEqual(d["framework_state"],"REPEATED_FRAMEWORK_RESTARTS")
        self.assertEqual(len(d["confirmed_framework_restarts"]),3)
        self.assertEqual(len(d["zygote_process_starts"]),4)
        self.assertEqual(d["system_server_exit_events"],[{"pid":2207,"seconds":940.711240}])
        self.assertFalse(d["cause_verified"])
        self.assertFalse(d["stable_boot_verified"])
    def test_run6_watchdog_correlation(self):
        # Exact PID/time pairs observed in run 48348149275.
        log="\n".join([
            "[ 216.677329][ T752] CPU: 2 UID: 1000 PID: 752 Comm: watchdog Not tainted",
            "[ 217.929092][ T1] init: Service 'zygote' (pid 518) received SIGKILL",
            "[ 350.290322][ T1237] CPU: 2 UID: 1000 PID: 1237 Comm: watchdog Not tainted",
            "[ 352.729084][ T1] init: Service 'zygote' (pid 1139) received SIGKILL",
            "[ 781.119919][ T1729] CPU: 3 UID: 1000 PID: 1729 Comm: watchdog Not tainted",
            "[ 787.031936][ T1] init: Service 'zygote' (pid 1561) received SIGKILL",
            "servicemanager: Tried to start aidl service activity as a lazy service, but was unable.",
            "servicemanager: Tried to start aidl service activity as a lazy service, but was unable.",
        ])
        d=summarize(log)
        self.assertEqual([x["delay_seconds"] for x in d["watchdog_trace_before_zygote_death"]],
                         [1.251763,2.438762,5.912017])
        self.assertEqual(d["lazy_aidl_service_start_failure_counts"],{"activity":2})
        self.assertFalse(d["cause_verified"])
    def test_no_correlation_for_distant_trace_or_audit(self):
        d=summarize("[ 10.0] CPU: 0 UID: 1000 PID: 1 Comm: watchdog\n"
                    "[ 29.5] avc: denied comm=\"watchdog\"\n"
                    "[ 30.0] init: Service 'zygote' (pid 12) received SIGKILL")
        self.assertEqual(d["watchdog_trace_before_zygote_death"],[])
    def test_denial_not_watchdog_kill(self):
        d=summarize('[ 190.533922][ T225] type=1400 audit: avc: denied { read } for comm="watchdog"')
        self.assertEqual(d["watchdog_access_denial_count"],1)
        self.assertEqual(d["watchdog_kernel_trace_count"],0)
        self.assertFalse(d["cause_verified"])
        self.assertEqual(d["framework_state"],"BOOT_NOT_CONFIRMED")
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
