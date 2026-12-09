#!/usr/bin/env python3
"""Regression tests based on the observed preset artifact labels (not raw XML)."""
import ast
import pathlib
import unittest
import xml.etree.ElementTree as ET

SOURCE=pathlib.Path(__file__).with_name("boot-compiled-preset.py")
TREE=ast.parse(SOURCE.read_text())
node=next(n for n in TREE.body if isinstance(n,ast.FunctionDef) and n.name=="welcome_dialog")
ns={"PKG":"com.qubevm.main.lab"}
exec(compile(ast.fix_missing_locations(ast.Module(body=[node],type_ignores=[])),str(SOURCE),"exec"),ns)
welcome=ns["welcome_dialog"]

def snapshot(title="QubeVM null",title_enabled="false",button_enabled="true"):
    return [ET.Element("node",{"resource-id":"com.qubevm.main.lab:id/alertTitle","text":title,"enabled":title_enabled}),
            ET.Element("node",{"text":"Welcome to Qube Emulator, a port of QEMU for Android devices. Qube can emulate several operating systems."}),
            ET.Element("node",{"resource-id":"android:id/button2","text":"OK","enabled":button_enabled})]

class Tests(unittest.TestCase):
    def test_observed_null_title(self):
        self.assertTrue(welcome(snapshot()))
    def test_known_version(self):
        self.assertTrue(welcome(snapshot(title="QubeVM 7.1.6")))
    def test_disabled_button(self):
        self.assertFalse(welcome(snapshot(button_enabled="false")))
    def test_unknown_title(self):
        self.assertFalse(welcome(snapshot(title="Unknown dialog")))
    def test_unrelated_message(self):
        nodes=snapshot()
        nodes[1].set("text","Unrelated permission request")
        self.assertFalse(welcome(nodes))
    def test_wrong_title_package(self):
        nodes=snapshot()
        nodes[0].set("resource-id","other:id/alertTitle")
        self.assertFalse(welcome(nodes))
    def test_duplicate_button(self):
        nodes=snapshot()
        self.assertFalse(welcome(nodes+[nodes[-1]]))
    def test_compile_source(self):
        compile(TREE,str(SOURCE),"exec")

if __name__=="__main__":
    unittest.main(verbosity=2)
