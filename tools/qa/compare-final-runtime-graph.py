#!/usr/bin/env python3
"""Compare exact runtime coordinate sets against the earlier pinned inventory."""
import hashlib
import json
import sys
from pathlib import Path

PINS = {
    'host': ('1fec14eb2d088579b49e1a1c8356ac7da9a6e75032f00fd2315f0482efd1226a', 35),
    'launcher': ('45a40fc765740093d5151415285561946d65c766ed7c754a570a970535b60a4f', 2),
}

def main(prior, actual):
    rows = []
    for role, (digest, count) in PINS.items():
        raw = (Path(prior)/role/'license-report.json').read_bytes()
        if hashlib.sha256(raw).hexdigest() != digest:
            raise ValueError('Prior inventory bytes changed: '+role)
        old = json.loads(raw)
        new = json.loads((Path(actual)/(role+'.json')).read_text())
        expected = [m['coordinate'] for m in old['modules']]
        observed = new['coordinates']
        if len(expected) != count or len(set(expected)) != count:
            raise ValueError('Unexpected prior scope: '+role)
        if old['configuration'] != 'releaseRuntimeClasspath' or new['configuration'] != old['configuration']:
            raise ValueError('Configuration mismatch')
        if old['unresolvedDependencies'] or new['unresolved'] or len(set(observed)) != len(observed):
            raise ValueError('Unresolved graph or duplicates')
        row = {'role':role,'previous':count,'current':len(observed),
               'added':sorted(set(observed)-set(expected)),
               'removed':sorted(set(expected)-set(observed))}
        rows.append(row)
        print(json.dumps(row),flush=True)
    result = {'scope':'selected runtime coordinate equality, not packaged DEX or binary equivalence',
              'entries':rows, 'pass':all(not r['added'] and not r['removed'] for r in rows)}
    (Path(actual)/'comparison.json').write_text(json.dumps(result,indent=2)+'\n')
    if not result['pass']:
        sys.exit('BLOCKED: final runtime graph differs')

if __name__=='__main__':
    main(*sys.argv[1:])
