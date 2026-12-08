#!/usr/bin/env python3
"""Collect declared publication evidence, not legal approval or new Gradle trust."""
import concurrent.futures
import hashlib
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zipfile
import io
from pathlib import Path

PIN = 'bf1577e286cab4078f64b3350f453139da5de7226da811a16cc0b9b29612c147'
ROOTS = {
    'repo.maven.apache.org': '/maven2/',
    'dl.google.com': '/dl/android/maven2/',
    'jitpack.io': '/',
}
TOKEN = re.compile(r'[A-Za-z0-9_.+\-]+')


def digest(data):
    return hashlib.sha256(data).hexdigest()


def validate_url(url):
    p = urllib.parse.urlsplit(url)
    if (p.scheme != 'https' or p.netloc not in ROOTS or
            not p.path.startswith(ROOTS[p.netloc]) or p.query or p.fragment or
            any(x in ('.', '..') for x in p.path.split('/')) or '%' in p.path):
        raise ValueError('Unexpected publication URL: ' + url)
    return url


class Redirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        validate_url(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def fetch(url, limit=2_000_000):
    validate_url(url)
    opener = urllib.request.build_opener(Redirect())
    req = urllib.request.Request(url, headers={'User-Agent': 'DriveBridge-publication-audit/1'})
    with opener.open(req, timeout=15) as response:
        validate_url(response.geturl())
        data = response.read(limit+1)
        if len(data) > limit:
            raise ValueError('Publication exceeds byte limit')
        return data


def read_pom(raw):
    if re.search(br'<!\s*(DOCTYPE|ENTITY)\b', raw, re.I):
        raise ValueError('DTD/entity forbidden')
    root = ET.fromstring(raw)
    ns = '{http://maven.apache.org/POM/4.0.0}' if root.tag.startswith('{') else ''
    if root.tag != ns+'project':
        raise ValueError('Unexpected POM root')
    def field(node, name):
        if node is None:
            return None
        val = node.findtext(ns+name)
        return val.strip() if val and val.strip() else None
    parent = root.find(ns+'parent')
    parent_id = [field(parent, x) for x in ('groupId','artifactId','version')] if parent is not None else None
    return {
        'coordinate': [field(root,'groupId') or field(parent,'groupId'),
                       field(root,'artifactId'),
                       field(root,'version') or field(parent,'version')],
        'parent': parent_id,
        'licenses': [{x:field(item,x) for x in ('name','url','distribution')}
                     for item in root.findall(ns+'licenses/'+ns+'license')],
        'scm': {x:field(root.find(ns+'scm'),x) for x in ('url','connection','tag')},
        'project_url': field(root,'url'),
    }


def plan(report):
    if report['counts'] != {'MATCH':481,'MISMATCH':0,'UNAVAILABLE':0} or len(report['entries']) != 481:
        raise ValueError('Unexpected report')
    groups = {}
    seen = set()
    for row in report['entries']:
        parts = row['coordinate'].split(':')
        if len(parts) != 4 or not all(TOKEN.fullmatch(p) for p in parts):
            raise ValueError('Invalid coordinate')
        key = ':'.join(parts[:3])
        if row['coordinate'] in seen or row['status'] != 'MATCH' or row['actual'] != row['expected']:
            raise ValueError('Invalid report row')
        seen.add(row['coordinate'])
        groups.setdefault(key, []).append(row)
    if len(groups) != 269:
        raise ValueError('Wrong component count')
    results = []
    for key, rows in sorted(groups.items()):
        group, name, version = key.split(':')
        origins = {urllib.parse.urlsplit(validate_url(r['source'])).netloc for r in rows}
        if len(origins) != 1:
            raise ValueError('Ambiguous repository origin')
        origin = origins.pop()
        base = 'https://'+origin+ROOTS[origin]+group.replace('.','/')+'/'+name+'/'+version+'/'
        filename = f'{name}-{version}.pom'
        pinned = [r for r in rows if r['coordinate'].endswith('.pom')]
        if len(pinned) > 1 or (pinned and pinned[0]['coordinate'].split(':')[-1] != filename):
            raise ValueError('Unexpected POM alias')
        results.append((key, base+filename, pinned[0]['expected'] if pinned else None))
    if sum(x[2] is not None for x in results) != 211:
        raise ValueError('Wrong pinned POM count')
    return results


def collect(item, output):
    key, url, expected = item
    result = {'coordinate':key, 'url':url, 'expected_sha256':expected}
    try:
        raw = fetch(url)
        actual = digest(raw)
        result['actual_sha256'] = actual
        result['bytes'] = len(raw)
        result['checksum_status'] = ('MATCH' if actual == expected else 'MISMATCH') if expected else 'NOT_IN_REVIEWED_XML'
        name = key.replace(':','__')+'.pom'
        (output/'poms'/name).write_bytes(raw)
        if result['checksum_status'] == 'MISMATCH':
            result['status'] = 'CHECKSUM_MISMATCH'
            return result
        fields = read_pom(raw)
        result.update(fields)
        result['declared_coordinate'] = result.pop('coordinate')
        result['coordinate'] = key
        actual_coord = ':'.join(x or '' for x in fields['coordinate'])
        if actual_coord != key:
            result['status'] = 'COORDINATE_UNRESOLVED'
        elif fields['licenses']:
            result['status'] = 'DIRECT_LICENSE_DECLARATION'
        elif fields['parent']:
            result['status'] = 'PARENT_REVIEW_REQUIRED'
        else:
            result['status'] = 'NO_LICENSE_DECLARATION'
    except (OSError, ValueError, ET.ParseError) as exc:
        result['status'] = 'UNAVAILABLE_OR_INVALID'
        result['error'] = type(exc).__name__+': '+str(exc)[:250]
    return result


def annotations_source(output):
    url = 'https://repo.maven.apache.org/maven2/org/jetbrains/annotations/13.0/annotations-13.0-sources.jar'
    result = {'url':url, 'scope':'published sources, not reproducible binary linkage'}
    try:
        raw = fetch(url, limit=5_000_000)
        result['sha256'] = digest(raw)
        result['bytes'] = len(raw)
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            if len(z.infolist()) > 1000 or sum(i.file_size for i in z.infolist()) > 10_000_000:
                raise ValueError('Unexpected source archive size')
            if z.testzip() is not None:
                raise ValueError('Source archive CRC error')
            files = []
            for info in z.infolist():
                if not info.filename.endswith('.java'):
                    continue
                text = z.read(info).decode('utf-8',errors='replace')
                files.append({'file':info.filename,
                    'apache_header': 'apache.org/licenses/LICENSE-2.0' in text,
                    'copyright_header': 'Copyright' in text})
            result['java_files'] = files
            result['license_notice_paths'] = [i.filename for i in z.infolist()
                if re.search(r'(^|/)(LICENSE|NOTICE)(\.|$)',i.filename,re.I)]
        (output/'annotations-13.0-sources.jar').write_bytes(raw)
        result['status'] = 'SOURCE_ARCHIVE_INSPECTED'
    except (OSError, ValueError, zipfile.BadZipFile) as exc:
        result['status'] = 'UNAVAILABLE_OR_INVALID'
        result['error'] = type(exc).__name__+': '+str(exc)[:250]
    return result


def main(report_path, output_path):
    raw = Path(report_path).read_bytes()
    if digest(raw) != PIN:
        raise ValueError('Unreviewed input bytes')
    items = plan(json.loads(raw))
    output = Path(output_path)
    (output/'poms').mkdir(parents=True, exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        rows = list(pool.map(lambda item:collect(item,output),items))
    counts = {}
    for row in rows:
        status = row['status']
        counts[status] = counts.get(status,0)+1
    result = {'scope':'publication declarations; no legal approval or new dependency trust',
              'components':len(rows), 'counts':counts, 'entries':rows,
              'annotations_13_source':annotations_source(output)}
    (output/'publication-inventory.json').write_text(json.dumps(result,indent=2)+'\n')
    print(json.dumps(counts,sort_keys=True),flush=True)
    if any(r.get('checksum_status') == 'MISMATCH' for r in rows):
        sys.exit('BLOCKED: pinned POM bytes differ')


if __name__ == '__main__':
    main(*sys.argv[1:])
