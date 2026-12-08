#!/usr/bin/env python3
"""Exact final-candidate evidence gate. Consistency, not publisher trust approval."""
import hashlib
import importlib.util
import sys
from pathlib import Path

PINNED = (
    ('host', 425, '848ee813ec501143597fd27928a1de2f88369d3fb317d79308a8393821d76663'),
    ('launcher', 349, 'cbdac3e1561a20abe81330b936e21f90c4bf0a504a97dffa38b0c67f1856745f'),
    ('report', None, 'bf1577e286cab4078f64b3350f453139da5de7226da811a16cc0b9b29612c147'),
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
