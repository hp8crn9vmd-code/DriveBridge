#!/usr/bin/env python3
"""Preserve upstream asset source trees; verify raw objects rather than checkout bytes."""
import hashlib, json, subprocess, sys, zipfile
from pathlib import Path

SPECS = [
    ('scrcpy','Genymobile/scrcpy','2926c06c5dc3064ae6d8db706f1a98a37cfcf3f0',371,'LICENSE','3325e9f36a470805cf20e3088d63669bf2a527b9'),
    ('golos-text','googlefonts/golos-text','d321a70cd12f84603617d4cf5d0e0321c2291dd9',7779,'OFL.txt','4db2dc99dd31ec2dd9655d3b71565a9959394ab1'),
    ('jetbrains-mono','JetBrains/JetBrainsMono','6a005ca77d9202aa12fc277aefa8f5bb4eb7f0cd',86,'OFL.txt','821a3dac22aff15a1f1c9689a1d79c45bb58ca39'),
]
def git(repo,*args):
    return subprocess.check_output(['git','-C',str(repo),*args],timeout=90)
def oid(data):
    return hashlib.sha1(b'blob '+str(len(data)).encode()+b'\0'+data).hexdigest()
def sha(data):
    return hashlib.sha256(data).hexdigest()
def snapshot(spec,repo,out):
    role,origin,commit,count,license_path,license_oid=spec
    if git(repo,'rev-parse','HEAD').decode().strip()!=commit:
        raise ValueError('Wrong checkout '+role)
    entries={}
    for line in git(repo,'ls-tree','-rz','--full-tree',commit).split(b'\0'):
        if not line: continue
        meta,name=line.split(b'\t',1)
        mode,kind,hash_id=meta.decode().split()
        path=name.decode()
        if kind!='blob' or mode not in ('100644','100755') or path in entries or path.startswith('/') or '..' in path.split('/'):
            raise ValueError('Unexpected tree entry '+path)
        entries[path]=(mode,hash_id)
    if len(entries)!=count or entries.get(license_path,('',None))[1]!=license_oid:
        raise ValueError('Unexpected tree or license '+role)
    target=out/(role+'-'+commit+'.zip')
    # Batch Git object reads, one process for thousands of files.
    proc=subprocess.Popen(['git','-C',str(repo),'cat-file','--batch'],stdin=subprocess.PIPE,stdout=subprocess.PIPE)
    try:
        with zipfile.ZipFile(target,'w',compression=zipfile.ZIP_DEFLATED) as z:
            for path,(mode,hash_id) in sorted(entries.items()):
                proc.stdin.write((hash_id+'\n').encode()); proc.stdin.flush()
                header=proc.stdout.readline().decode().split()
                if len(header)!=3 or header[:2]!=[hash_id,'blob']:
                    raise ValueError('Unexpected object header '+path)
                size=int(header[2])
                if size<0 or size>30_000_000: raise ValueError('Blob size limit '+path)
                raw=proc.stdout.read(size)
                if len(raw)!=size or proc.stdout.read(1)!=b'\n' or oid(raw)!=hash_id:
                    raise ValueError('Blob mismatch '+path)
                info=zipfile.ZipInfo(path,(1980,1,1,0,0,0))
                info.create_system=3
                info.external_attr=int(mode,8)<<16
                info.compress_type=zipfile.ZIP_DEFLATED
                z.writestr(info,raw)
        proc.stdin.close()
        if proc.wait(timeout=30)!=0: raise ValueError('Git batch failed')
    finally:
        if proc.poll() is None: proc.kill(); proc.wait()
    with zipfile.ZipFile(target) as z:
        if len(z.namelist())!=count or set(z.namelist())!=set(entries) or z.testzip() is not None:
            raise ValueError('Archive coverage/CRC mismatch')
        for i in z.infolist():
            mode,hash_id=entries[i.filename]
            if oid(z.read(i))!=hash_id or i.external_attr>>16!=int(mode,8):
                raise ValueError('Archive content/mode mismatch '+i.filename)
    row={'role':role,'repository':origin,'commit':commit,'file':target.name,'bytes':target.stat().st_size,'sha256':sha(target.read_bytes()),'verified_git_blobs':count,'license_blob':license_oid}
    print(json.dumps(row),flush=True)
    return row
def main():
    out=Path(sys.argv[4]);out.mkdir(exist_ok=False)
    rows=[snapshot(spec,Path(repo),out) for spec,repo in zip(SPECS,sys.argv[1:4])]
    (out/'asset-source-manifest.json').write_text(json.dumps({'scope':'upstream source snapshots; no source-to-binary equivalence claim','release_authorized':False,'archives':rows},indent=2)+'\n')
if __name__=='__main__':
    if len(sys.argv)!=5: raise ValueError('Expected three checkouts and output')
    main()
