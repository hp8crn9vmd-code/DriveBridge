#!/usr/bin/env python3
"""Exact final-candidate evidence gate. Consistency, not publisher trust approval."""
import hashlib
import importlib.util
import sys
from pathlib import Path

PINNED = (
    ('host', 425, '848ee813ec501143597fd27928a1de2f88369d3fb317d79308a8393821d76663'),
    ('launcher', 350, '3be0b2003cd621aa37189d2fa459fcf75b5230e2f0079fca7dbcb7bfa321fdf0'),
    ('report', None, '6209e95bb31eb0b3371e5df1d37418c9c58dbc43c0dc6fdc53645c19060e0a97'),
)


def load(name):
    spec = importlib.util.spec_from_file_location(name, Path(__file__).with_name(name + '.py'))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def check(host, launcher, report):
    structure = load('check-metadata-structure')
    consistency = load('check-reviewed-dependency-metadata')
    for path, (role, count, digest) in zip((host, launcher, report), PINNED):
        if hashlib.sha256(Path(path).read_bytes()).hexdigest() != digest:
            raise ValueError('Unreviewed bytes: ' + role)
        if count is not None and structure.check(path) != count:
            raise ValueError('Unexpected entry count: ' + role)
    if consistency.check(host, launcher, report) != 481:
        raise ValueError('Unexpected reviewed union')
    return 481


if __name__ == '__main__':
    try:
        if len(sys.argv) != 4:
            raise ValueError('Expected host XML, Launcher XML and reviewed JSON')
        print(f'PASS: {check(*sys.argv[1:])} pinned, structurally valid consistency entries; not trust approval.')
    except (ValueError, OSError, KeyError, TypeError) as exc:
        sys.exit(f'BLOCKED: {exc}')
