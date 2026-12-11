#!/usr/bin/env python3
"""Offline negative controls against actual reviewed input XML."""
import importlib.util
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

spec = importlib.util.spec_from_file_location('structure', Path(__file__).with_name('check-metadata-structure.py'))
gate = importlib.util.module_from_spec(spec)
spec.loader.exec_module(gate)
NS = gate.NS


def run(path):
    assert gate.check(path) > 0
    original = Path(path).read_text()
    with tempfile.TemporaryDirectory() as directory:
        candidate = Path(directory) / 'candidate.xml'
        def rejects(name, mutation):
            root = ET.fromstring(original)
            mutation(root)
            ET.ElementTree(root).write(candidate, encoding='utf-8')
            try:
                gate.check(candidate)
            except ValueError:
                print('PASS reject', name)
            else:
                raise AssertionError('Accepted ' + name)
        rejects('extra root section', lambda r: ET.SubElement(r, NS+'trusted-artifacts'))
        rejects('duplicate configuration', lambda r: r.append(r[0]))
        rejects('duplicate components', lambda r: r.append(r[1]))
        rejects('unknown configuration entry', lambda r: ET.SubElement(r[0], NS+'trusted-keys'))
        rejects('duplicate verify flag', lambda r: r[0].append(r[0][0]))
        rejects('disabled verification', lambda r: setattr(r[0][0], 'text', 'false'))
        rejects('unexpected signature mode', lambda r: setattr(r[0][1], 'text', 'true'))
        rejects('unknown root attribute', lambda r: r.set('unexpected', 'true'))
        rejects('duplicate component', lambda r: r[1].append(r[1][0]))
        rejects('duplicate artifact', lambda r: r[1][0].append(r[1][0][0]))
        rejects('extra checksum attribute', lambda r: r[1][0][0][0].set('also-trust', 'x'))
        rejects('alternate checksum', lambda r: ET.SubElement(r[1][0][0][0], NS+'also-trust', {'value':'0'*64}))
        rejects('malformed hash', lambda r: r[1][0][0][0].set('value', 'bad'))
        candidate.write_text('<!DOCTYPE verification-metadata [<!ENTITY x "true">]>\n' + original.split('?>', 1)[1])
        try:
            gate.check(candidate)
        except ValueError:
            print('PASS reject DTD')
        else:
            raise AssertionError('Accepted DTD')
    print('PASS: 14 negative controls and original input')

if __name__ == '__main__':
    run(sys.argv[1])
