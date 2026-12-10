"""Unit tests for the actual ARM64 capture functions, without starting a VM."""
import ast
import json
import pathlib
import types
import unittest
from unittest.mock import Mock

SOURCE = pathlib.Path(__file__).with_name("capture-android17-arm64.py")
TREE = ast.parse(SOURCE.read_text(), filename=str(SOURCE))

def load_function(name, **namespace):
    matches = [node for node in ast.walk(TREE)
               if isinstance(node, ast.FunctionDef) and node.name == name]
    if len(matches) != 1:
        raise AssertionError("Expected one function: " + name)
    module = ast.Module(body=matches, type_ignores=[])
    exec(compile(ast.fix_missing_locations(module), str(SOURCE), "exec"), namespace)
    return namespace[name]

class InputTests(unittest.TestCase):
    def setUp(self):
        self.calls = []
        self.mice = [{"current": True, "absolute": True}]
        self.sleep = Mock()
        self.selection_works = True
        def qmp(command, arguments=None):
            self.calls.append((command, arguments))
            if command == "query-mice":
                return self.mice
            if command == "human-monitor-command" and self.selection_works:
                index = int(arguments["command-line"].split()[-1])
                self.mice = [dict(m,current=m.get("index")==index) for m in self.mice]
            return {}
        self.click = load_function("guarded_absolute_click", qmp=qmp, json=json,
                                   time=types.SimpleNamespace(sleep=self.sleep))

    def test_normalization_and_event_order(self):
        evidence = {}
        self.click(1130, 687, 1280, 800, evidence)
        self.assertEqual(evidence["normalized_pointer"],
                         [round(1130*32767/1279), round(687*32767/799)])
        self.assertEqual(evidence["guest_pixel"], [1130, 687])
        events = [args["events"] for command, args in self.calls[1:]]
        self.assertEqual([e["type"] for e in events[0]], ["abs","abs"])
        self.assertEqual([e[0]["data"]["down"] for e in events[1:]], [True,False])
        self.assertTrue(evidence["qmp_acknowledged"])

    def test_axis_endpoints(self):
        for pixel, expected in ((0,0),(1279,32767)):
            evidence = {}
            self.click(pixel, 0, 1280, 800, evidence)
            self.assertEqual(evidence["normalized_pointer"], [expected,0])

    def test_tutorial_swipe_holds_and_releases_same_guest_pointer(self):
        evidence = {}
        self.click(640, 790, 1280, 800, evidence, drag_to=(640, 400))
        events = [args["events"] for command, args in self.calls if command == "input-send-event"]
        self.assertTrue(events[1][0]["data"]["down"])
        self.assertEqual(len(events[2:-1]), 10)
        self.assertEqual(events[-2][1]["data"]["value"], round(400*32767/799))
        self.assertFalse(events[-1][0]["data"]["down"])
        self.assertEqual(evidence["guest_drag_end"], [640, 400])
        self.assertTrue(evidence["qmp_acknowledged"])

    def test_out_of_bounds_swipe_never_presses_guest_pointer(self):
        with self.assertRaises(ValueError):
            self.click(640, 790, 1280, 800, {}, drag_to=(640, -1))
        self.assertEqual([command for command, _ in self.calls], ["query-mice"])

    def test_invalid_coordinates_never_send_input(self):
        for args in ((-1,0,1280,800),(1280,0,1280,800),(0,800,1280,800),(0,0,1,800)):
            self.calls.clear()
            with self.assertRaises(ValueError):
                self.click(*args,{})
            self.assertEqual([c[0] for c in self.calls], ["query-mice"])

    def test_missing_or_ambiguous_absolute_pointer(self):
        for mice in ([],[{"current":True,"absolute":False}],
                     [{"current":False,"absolute":True}],
                     [{"current":True,"absolute":True}]*2):
            self.calls.clear()
            self.mice = mice
            with self.assertRaises(RuntimeError):
                self.click(1,1,1280,800,{})
            self.assertEqual([c[0] for c in self.calls], ["query-mice"])

    def test_run19_relative_mouse_conflict_recovered(self):
        self.mice = [{"index":1,"name":"QEMU HID Tablet","current":False,"absolute":True},
                     {"index":2,"name":"QEMU HID Mouse","current":True,"absolute":False}]
        evidence = {}
        self.click(1130,687,1280,800,evidence)
        self.assertEqual(self.calls[1],("human-monitor-command",{"command-line":"mouse_set 1"}))
        self.assertEqual(self.calls[2][0],"query-mice")
        self.assertEqual(evidence["selected_pointer"]["index"],1)
        self.assertTrue(evidence["qmp_acknowledged"])

    def test_selection_failure_never_sends_input(self):
        self.selection_works=False
        self.mice=[{"index":1,"current":False,"absolute":True},
                   {"index":2,"current":True,"absolute":False}]
        with self.assertRaises(RuntimeError):
            self.click(1,1,1280,800,{})
        self.assertEqual([c[0] for c in self.calls],["query-mice","human-monitor-command","query-mice"])

    def test_release_even_on_interrupted_hold(self):
        self.sleep.side_effect = [None, RuntimeError("interrupted")]
        evidence = {}
        with self.assertRaises(RuntimeError):
            self.click(1,1,1280,800,evidence)
        self.assertEqual(self.calls[-1][1]["events"][0]["data"]["down"],False)
        self.assertFalse(evidence["qmp_acknowledged"])

    def test_guest_observation_without_adb(self):
        observe = load_function("input_guest_observation", adb_started=False)
        result = observe("before-start")
        self.assertEqual(result["reason"],"isolated_adb_not_ready")
        self.assertFalse(result["delivery_verified"])

    def test_run22_reviewed_anr_signature(self):
        match=load_function("reviewed_anr_match")
        signature=("e5289c009b7dbc1197c971883fa1e71e800744bbe7318aa54485c0cb7bc8b7f5",
                   "0c194660b8fc4fbf5d7ee840c055b1be7d13083eebbb0a22e2bcb713883208ff")
        self.assertEqual(match(signature),("system_process",463,449))
        self.assertIsNone(match((signature[0],"0"*64)))
        self.assertIsNone(match(tuple(reversed(signature))))

    def test_native_arm64_reviewed_anr_signatures(self):
        match = load_function("reviewed_anr_match")
        first = ("f0f349b5d95b01e08bc6878e9740a02f70d224026dc8dfeb18af9bc0c07b271a",
                 "8e3baf901a8b09a36bf6474420fbd579c5a821c21dcf8c876855b52293175002")
        later = ("e5289c009b7dbc1197c971883fa1e71e800744bbe7318aa54485c0cb7bc8b7f5",
                 "2fd022b1170e6346bb73fd56d558c92ab93bebb12756b44f2bee60b41e180a56")
        self.assertEqual(match(first), ("system_process", 463, 466))
        self.assertEqual(match(later), ("system_process", 463, 449))
        self.assertIsNone(match((first[0], later[1])))
        self.assertIsNone(match((later[0], first[1])))

    def test_native_arm64_language_dialog_wait(self):
        match = load_function("reviewed_anr_match")
        signature = ("db1653e22d4927bf546e40a26c113b8bd8465a9a25367b5010e215d7af6f9e9a",
                     "a3ff139211376322dab726475382900d1f0e2b6ebea04faa02c7dfd1653de374")
        self.assertEqual(match(signature), ("systemui", 463, 452))
        self.assertIsNone(match((signature[0], "0" * 64)))

    def test_run22_isolated_rectangle(self):
        guard=load_function("reviewed_xvfb_rectangle")
        self.assertTrue(guard((2560,1440),(960,480,2240,1280)))
        for size,bbox in [((1280,800),(960,480,2240,1280)),
                          ((2560,1440),(959,480,2239,1280)),
                          ((2560,1440),None)]:
            self.assertFalse(guard(size,bbox))

    def test_entire_capture_source_compiles(self):
        compile(TREE, str(SOURCE), "exec")

if __name__ == "__main__":
    unittest.main(verbosity=2)
