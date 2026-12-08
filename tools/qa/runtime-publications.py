#!/usr/bin/env python3
"""Check actual runtime publications and collect notice/source evidence, not approval."""
import concurrent.futures
import hashlib
import importlib.util
import io
import json
import re
import sys
import zipfile
from pathlib import Path

spec = importlib.util.spec_from_file_location('publication', Path(__file__).with_name('publication-license-inventory.py'))
pub = importlib.util.module_from_spec(spec)
spec.loader.exec_module(pub)
PINS = {
    'host': '1fec14eb2d088579b49e1a1c8356ac7da9a6e75032f00fd2315f0482efd1226a',
    'launcher': '45a40fc765740093d5151415285561946d65c766ed7c754a570a970535b60a4f',
}
LIMIT = 40_000_000
NOTICE = re.compile(r'(^|/)(LICENSE|LICENCE|NOTICE|COPYING|COPYRIGHT|THIRD[-_ ]PARTY)([._ -]|$)', re.I)


def checked(path, expected):
    raw = Path(path).read_bytes()
    if pub.digest(raw) != expected:
        raise ValueError('Unreviewed input: '+str(path))
    return json.loads(raw)


def open_zip(raw):
    z = zipfile.ZipFile(io.BytesIO(raw))
    infos = z.infolist()
    if len(infos) > 100_000 or sum(x.file_size for x in infos) > 200_000_000:
        z.close()
        raise ValueError('Archive limits exceeded')
    if len({i.filename for i in infos}) != len(infos) or z.testzip() is not None:
        z.close()
        raise ValueError('Duplicate entries or invalid CRC')
    return z


def notices(z, output, prefix=''):
    rows = []
    for i in z.infolist():
        if i.is_dir() or not NOTICE.search(i.filename):
            continue
        if i.file_size > 2_000_000:
            raise ValueError('Oversize notice')
        data = z.read(i)
        sha = pub.digest(data)
        (output/'notices'/sha).write_bytes(data)
        rows.append({'path':prefix+i.filename,'bytes':len(data),'sha256':sha})
    return rows


def inspect(row, output):
    coord = row['coordinate']
    url = row['source']
    if url.endswith('.sha256'):
        url = url[:-7]
    result = {'coordinate':coord,'url':url,'expected_sha256':row['expected']}
    try:
        raw = pub.fetch(url, LIMIT)
        result.update(actual_sha256=pub.digest(raw), bytes=len(raw))
        if result['actual_sha256'] != row['expected']:
            result['status'] = 'MISMATCH'
            return result
        with open_zip(raw) as z:
            records = notices(z,output)
            for i in z.infolist():
                if coord.endswith('.aar') and i.filename.endswith('.jar'):
                    if i.file_size > LIMIT:
                        raise ValueError('Oversize nested JAR')
                    with open_zip(z.read(i)) as nested:
                        records.extend(notices(nested,output,i.filename+'!/'))
            result['notices'] = records
        result['status'] = 'MATCH_INSPECTED'
    except (OSError,ValueError,zipfile.BadZipFile,RuntimeError) as exc:
        result['status'] = 'UNAVAILABLE_OR_INVALID'
        result['error'] = type(exc).__name__+': '+str(exc)[:250]
    return result


def source_inspect(item, output):
    coord, pom_url, _ = item
    group, name, version = coord.split(':')
    url = pom_url[:-4]+'-sources.jar'
    result = {'coordinate':coord,'url':url,'scope':'published sources; not source-to-binary proof'}
    try:
        raw = pub.fetch(url, LIMIT)
        result.update(sha256=pub.digest(raw),bytes=len(raw))
        with open_zip(raw) as z:
            counts = {'source_files':0,'copyright_headers':0,'apache_license_urls':0,'mit_permission_headers':0}
            for i in z.infolist():
                if i.is_dir() or not i.filename.endswith(('.java','.kt','.aidl','.c','.cpp','.h')):
                    continue
                if i.file_size > 2_000_000:
                    raise ValueError('Oversize source file')
                text = z.read(i).decode('utf-8',errors='replace')
                counts['source_files'] += 1
                counts['copyright_headers'] += bool(re.search(r'copyright',text[:8000],re.I))
                counts['apache_license_urls'] += 'apache.org/licenses/LICENSE-2.0' in text[:8000]
                counts['mit_permission_headers'] += 'Permission is hereby granted, free of charge' in text[:8000]
            result.update(counts)
            result['notices'] = notices(z,output)
        (output/'sources'/(coord.replace(':','__')+'.jar')).write_bytes(raw)
        result['status'] = 'SOURCE_ARCHIVE_INSPECTED'
    except (OSError,ValueError,zipfile.BadZipFile,RuntimeError) as exc:
        result['status'] = 'UNAVAILABLE_OR_INVALID'
        result['error'] = type(exc).__name__+': '+str(exc)[:250]
    return result


def main(report_path, runtime_dir, output_dir):
    report = checked(report_path,pub.PIN)
    inventory = set()
    for role, count in [('host',35),('launcher',2)]:
        r = checked(Path(runtime_dir)/role/'license-report.json',PINS[role])
        if r['configuration'] != 'releaseRuntimeClasspath' or r['unresolvedDependencies'] or len(r['modules']) != count:
            raise ValueError('Unexpected runtime evidence')
        inventory.update(x['coordinate'] for x in r['modules'])
    if len(inventory) != 37:
        raise ValueError('Unexpected runtime component union')
    rows = [r for r in report['entries'] if r['coordinate'].rsplit(':',1)[0] in inventory and r['coordinate'].endswith(('.aar','.jar'))]
    if len(rows) != 32:
        raise ValueError('Unexpected binary fingerprint coverage')
    sources = [item for item in pub.plan(report) if item[0] in inventory and item[0].startswith(('androidx.','dev.rikka.shizuku:'))]
    if len(sources) != 16:
        raise ValueError('Unexpected source scope')
    output = Path(output_dir)
    for d in ['notices','sources']:
        (output/d).mkdir(parents=True,exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        binaries = list(pool.map(lambda row:inspect(row,output),rows))
        source_rows = list(pool.map(lambda item:source_inspect(item,output),sources))
    result = {'scope':'earlier resolved runtime graph; publication archive evidence only',
              'runtime_components':37,'binary_fingerprints':32,'binaries':binaries,'sources':source_rows}
    (output/'runtime-publications.json').write_text(json.dumps(result,indent=2)+'\n')
    for key, rows in [('binaries',binaries),('sources',source_rows)]:
        print(key,json.dumps({s:sum(r['status']==s for r in rows) for s in sorted({r['status'] for r in rows})}),flush=True)
    if any(x['status'] != 'MATCH_INSPECTED' for x in binaries):
        sys.exit('BLOCKED: runtime binary inspection incomplete')


if __name__ == '__main__':
    main(*sys.argv[1:])
