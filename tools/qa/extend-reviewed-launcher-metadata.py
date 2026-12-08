#!/usr/bin/env python3
"""Copy only already reviewed host entries absent from the Launcher cold-cache list."""
import copy
import importlib.util
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

spec = importlib.util.spec_from_file_location("gate", Path(__file__).with_name("check-reviewed-dependency-metadata.py"))
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)
NS = gate.NS
ADDITIONS = {
    "com.google.guava:guava-parent:33.4.0-jre:guava-parent-33.4.0-jre.pom",
    "org.junit:junit-bom:5.10.2:junit-bom-5.10.2.module",
    "org.junit:junit-bom:5.11.0-M2:junit-bom-5.11.0-M2.module",
}

def extend(host_path, launcher_path, report_path, output_xml, output_report):
    gate.require(gate.check(host_path, launcher_path, report_path) == 481, "Wrong prior union")
    host, launcher = gate.read_metadata(host_path), gate.read_metadata(launcher_path)
    gate.require((len(host), len(launcher), len(host.keys() & launcher.keys())) == (425,346,290), "Wrong prior inputs")
    gate.require(ADDITIONS <= host.keys() and not (ADDITIONS & launcher.keys()), "Unexpected addition scope")
    report = json.loads(Path(report_path).read_text())
    prior_entries = copy.deepcopy(report["entries"])
    old = ET.parse(launcher_path)
    components = old.getroot().find(NS + "components")
    host_components = ET.parse(host_path).getroot().find(NS + "components")
    def coordinate(c):
        return ":".join(c.attrib[k] for k in ("group","name","version"))
    for key in sorted(ADDITIONS):
        component_key, filename = key.rsplit(":", 1)
        source = next(c for c in host_components if coordinate(c) == component_key)
        artifact = next(a for a in source if a.attrib["name"] == filename)
        target = next((c for c in components if coordinate(c) == component_key), None)
        if target is None:
            target = ET.SubElement(components, NS + "component", source.attrib)
        target.append(copy.deepcopy(artifact))
    for c in components:
        c[:] = sorted(c, key=lambda a: a.attrib["name"])
    components[:] = sorted(components, key=coordinate)
    ET.register_namespace("", NS[1:-1])
    ET.indent(old, space="   ")
    old.write(output_xml, encoding="utf-8", xml_declaration=True)
    actual = gate.read_metadata(output_xml)
    gate.require(actual == (launcher | {k:host[k] for k in ADDITIONS}), "Unexpected metadata change")
    gate.require((host | actual) == (host | launcher), "Reviewed union changed")
    report["launcher"] = len(actual)
    report["shared"] = len(host.keys() & actual.keys())
    gate.require(report["entries"] == prior_entries, "Evidence rows changed")
    Path(output_report).write_text(json.dumps(report, indent=2) + "\n")
    gate.require(gate.check(host_path, output_xml, output_report) == 481, "Extended gate failed")
    print("PASS: 3 previously reviewed coordinates copied; host=425 launcher=349 shared=293 unique=481")
    for key in sorted(ADDITIONS):
        print(key, host[key])

if __name__ == "__main__":
    extend(*sys.argv[1:])
