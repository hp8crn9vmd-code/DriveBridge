#!/usr/bin/env python3
"""Check exact consistency of reviewed Gradle candidates; never grant trust."""
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

NS = '{https://schema.gradle.org/dependency-verification}'


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def read_metadata(path):
    root = ET.parse(path).getroot()
    require(root.tag == NS + 'verification-metadata', 'Unexpected metadata schema')
    config = root.find(NS + 'configuration')
    require(config is not None, 'Missing configuration')
    require(config.findtext(NS + 'verify-metadata') == 'true', 'Metadata verification disabled')
    require(all(x.tag in {NS + 'verify-metadata', NS + 'verify-signatures'} for x in config), 'Unexpected verification exception or configuration')
    result = {}
    for component in root.findall(f'{NS}components/{NS}component'):
        for artifact in component:
            require(artifact.tag == NS + 'artifact', 'Unexpected component element')
            key = ':'.join([component.attrib[k] for k in ('group', 'name', 'version')] + [artifact.attrib['name']])
            require(key not in result, f'Duplicate coordinate: {key}')
            require(len(artifact) == 1 and artifact[0].tag == NS + 'sha256' and not len(artifact[0]), f'Unexpected verification entry: {key}')
            value = artifact[0].attrib['value']
            require(re.fullmatch('[0-9a-f]{64}', value), f'Invalid SHA-256: {key}')
            result[key] = value
    require(result, 'Empty metadata')
    return result


def check(host_path, launcher_path, report_path):
    host, launcher = read_metadata(host_path), read_metadata(launcher_path)
    shared = host.keys() & launcher.keys()
    require(all(host[k] == launcher[k] for k in shared), 'Shared coordinate checksum conflict')
    expected = host | launcher
    report = json.loads(Path(report_path).read_text())
    for field, value in [('host', len(host)), ('launcher', len(launcher)), ('shared', len(shared)), ('unique', len(expected))]:
        require(report[field] == value, f'Incorrect report count: {field}')
    rows = report['entries']
    require(len(rows) == len(expected), 'Report entry count mismatch')
    seen = set()
    for row in rows:
        key = row['coordinate']
        require(key in expected and key not in seen, f'Unexpected or duplicate report entry: {key}')
        seen.add(key)
        require(row['status'] == 'MATCH', f'Unverified coordinate: {key}')
        require(row['expected'] == row['actual'] == expected[key], f'Fingerprint mismatch: {key}')
        require(row.get('source', '').startswith('https://'), f'Missing HTTPS evidence source: {key}')
    require(seen == expected.keys(), 'Incomplete report coverage')
    require(report['counts'] == {'MATCH': len(expected), 'MISMATCH': 0, 'UNAVAILABLE': 0}, 'Report summary mismatch')
    return len(expected)


if __name__ == '__main__':
    try:
        count = check(*sys.argv[1:])
    except (ValueError, KeyError, TypeError, OSError, ET.ParseError) as exc:
        sys.exit(f'BLOCKED: {exc}')
    print(f'PASS: {count} exact report-to-metadata matches; consistency only, not trust approval.')
