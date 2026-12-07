#!/usr/bin/env python3
"""Extract declared POM license metadata, preserving unknowns for human review."""
import argparse
import json
from pathlib import Path
import xml.etree.ElementTree as ET


def local_name(tag):
    return tag.rsplit("}", 1)[-1]


def child(node, name):
    return next((n for n in node if local_name(n.tag) == name), None) if node is not None else None


def value(node, name):
    n = child(node, name)
    return (n.text or "").strip() if n is not None else ""


def inspect_inventory(directory):
    inventory = json.loads((directory / "inventory.json").read_text())
    rows = []
    for module in inventory["modules"]:
        row = {"coordinate": module["coordinate"], "licenses": [], "parent": None,
               "status": "REVIEW_REQUIRED"}
        if not module["pom"]:
            row["reason"] = "MISSING_POM"
        else:
            try:
                root = ET.parse(directory / module["pom"]).getroot()
                licenses = child(root, "licenses")
                if licenses is not None:
                    row["licenses"] = [{"name": value(n, "name"), "url": value(n, "url")}
                                       for n in licenses if local_name(n.tag) == "license"]
                parent = child(root, "parent")
                if parent is not None:
                    row["parent"] = ":".join(value(parent, k) for k in ("groupId", "artifactId", "version"))
                if row["licenses"] and all(x["name"] and "${" not in x["name"] for x in row["licenses"]):
                    row["status"] = "DECLARED_NOT_REVIEWED"
                    row["reason"] = "POM_DECLARATION_ONLY"
                else:
                    row["reason"] = "PARENT_OR_UPSTREAM_REVIEW_REQUIRED"
            except (ET.ParseError, OSError) as exc:
                row["reason"] = type(exc).__name__
        rows.append(row)
    report = {"configuration": inventory["configuration"], "modules": rows,
              "unresolvedDependencies": inventory["unresolvedDependencies"],
              "scope": "Selected Maven runtime modules only; POM declarations are not license approval.",
              "reviewRequired": sum(r["status"] == "REVIEW_REQUIRED" for r in rows)}
    (directory / "license-report.json").write_text(json.dumps(report, indent=2) + "\n")
    print(f"{directory.name}: {len(rows)} modules, {report['reviewRequired']} missing/ambiguous declarations")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("directories", nargs="+", type=Path)
    args = parser.parse_args()
    for directory in args.directories:
        inspect_inventory(directory)
