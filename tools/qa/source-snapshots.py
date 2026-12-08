#!/usr/bin/env python3
"""Create and verify candidate source snapshots; not a complete GPL approval."""
import hashlib
import json
import re
import subprocess
import sys
import zipfile
from pathlib import Path

SPECS = (
    ('host', 'hp8crn9vmd-code/DriveBridge', '554f9091a10cc552dab7c0fa14cfdc4081f0ab1e', 847),
    ('launcher', 'hp8crn9vmd-code/DriveBridge-Launcher', '888996c0793be66f737dcdff7d99f19b5a7001c7', 117),
    ('spake2-java', 'Flyfish233/spake2-java', '809ad7aa731f475c07763b1ad2c165ae192dfb5f', 19),
)
FORBIDDEN = re.compile(r'(^|/)(\.env(?:\.[^/]+)?|signing\.properties|local\.properties|[^/]+\.(jks|keystore|p12|pfx|pem|key))$', re.I)
REQUIRED = {
    'host': ['LICENSE','android/settings.gradle.kts','android/app/build.gradle.kts','android/gradlew','android/gradle/wrapper/gradle-wrapper.jar','android/gradle/verification-metadata.xml','sdk/desktop-panel-v1/build.gradle.kts','tools/logdiag_rules.json','android/app/src/main/assets/dex/SPAKE2-JAVA-LICENSE.txt'],
    'launcher': ['LICENSE','NOTICE.md','settings.gradle.kts','app/build.gradle.kts','gradlew','gradle/wrapper/gradle-wrapper.jar','gradle/verification-metadata.xml','profile-sdk/build.gradle.kts'],
    'spake2-java': ['LICENSE'],
}

def git(repo, *args):
    return subprocess.check_output(['git','-C',str(repo),*args], timeout=60)

def sha256(data):
    return hashlib.sha256(data).hexdigest()

def snapshot(spec, repo, output):
    role, origin, commit, expected = spec
    if git(repo, 'rev-parse','HEAD').decode().strip() != commit:
        raise ValueError('Wrong checkout: '+role)
    tracked = {}
    for line in git(repo,'ls-tree','-rz','--full-tree',commit).split(b'\0'):
        if not line:
            continue
        meta, path = line.split(b'\t',1)
        mode, kind, oid = meta.decode().split()
        path = path.decode('utf-8')
        if kind != 'blob' or mode not in ('100644','100755') or FORBIDDEN.search(path):
            raise ValueError('Unreviewed tree entry: '+role+'/'+path)
        if path in tracked:
            raise ValueError('Duplicate tree path')
        tracked[path] = (oid, mode)
    if len(tracked) != expected or not set(REQUIRED[role]) <= tracked.keys():
        raise ValueError('Missing expected source/build files: '+role)
    name = role+'-'+commit+'.zip'
    target = output/name
    # git archive may apply attributes such as eol/export-subst. Read raw objects instead.
    with zipfile.ZipFile(target, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for path, (oid, mode) in sorted(tracked.items()):
            raw = git(repo, 'cat-file', 'blob', oid)
            info = zipfile.ZipInfo(path, date_time=(1980,1,1,0,0,0))
            info.create_system = 3
            info.external_attr = int(mode,8) << 16
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, raw)
    with zipfile.ZipFile(target) as z:
        files = [i for i in z.infolist() if not i.is_dir()]
        if len(files) != len(tracked) or set(i.filename for i in files) != set(tracked) or z.testzip() is not None:
            raise ValueError('Archive file coverage or CRC error: '+role)
        for i in files:
            raw = z.read(i)
            oid = hashlib.sha1(b'blob '+str(len(raw)).encode()+b'\0'+raw).hexdigest()
            if oid != tracked[i.filename][0] or (i.external_attr >> 16) != int(tracked[i.filename][1],8):
                raise ValueError('Archived blob mismatch: '+i.filename)
    print('PASS',role,len(tracked),'exact archived blobs',flush=True)
    return {'role':role,'repository':origin,'commit':commit,'file':name,'bytes':target.stat().st_size,'sha256':sha256(target.read_bytes()),'verified_git_blobs':len(tracked)}

def main():
    if len(sys.argv)!=5:
        raise ValueError('Expected host, launcher, spake2 checkouts and output directory')
    output=Path(sys.argv[4])
    output.mkdir(parents=True,exist_ok=False)
    rows=[snapshot(spec,Path(repo),output) for spec,repo in zip(SPECS,sys.argv[1:4])]
    manifest={'scope':'exact repository source snapshots; not complete corresponding-source certification',
              'release_authorized':False,'archives':rows,
              'remaining':['confirm corresponding source for all linked non-system components',
                           'review artifact-specific notices and any required installation information',
                           'associate exact final signed APK with reviewed source and build flags',
                           'verify source availability alongside distributed object code']}
    (output/'source-snapshot-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
    print('PASS total exact source tree blobs',sum(r['verified_git_blobs'] for r in rows),flush=True)

if __name__=='__main__':
    main()
