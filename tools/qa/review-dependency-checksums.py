#!/usr/bin/env python3
"""Re-fetch Gradle verification candidates from configured public repositories.

This is a consistency check against repository-published digests/bytes, not
proof of upstream maintainer identity, artifact safety, or license compliance.
No generated hash is automatically accepted.
"""
import concurrent.futures as cf
import hashlib
import json
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

NS={"v":"https://schema.gradle.org/dependency-verification"}
CENTRAL="https://repo.maven.apache.org/maven2/"
GOOGLE="https://dl.google.com/dl/android/maven2/"
PLUGINS="https://plugins.gradle.org/m2/"
JITPACK="https://jitpack.io/"
MAX_BYTES=400*1024*1024


def parse(path):
    root=ET.parse(path).getroot()
    assert root.findtext("v:configuration/v:verify-metadata",namespaces=NS)=="true"
    out={}
    for component in root.findall("v:components/v:component",NS):
        group,name,version=(component.attrib[k] for k in ("group","name","version"))
        for artifact in component.findall("v:artifact",NS):
            fname=artifact.attrib["name"]
            values=artifact.findall("v:sha256",NS)
            assert len(values)==1, (group,name,version,fname)
            digest=values[0].attrib["value"].lower()
            assert re.fullmatch("[a-f0-9]{64}",digest)
            assert all(re.fullmatch(r"[A-Za-z0-9_.+\-]+",x) and x not in (".","..") for x in (group,name,version,fname))
            key=(group,name,version,fname)
            if key in out:
                assert out[key]==digest
            out[key]=digest
    return out


def origins(group):
    if group=="com.github.Flyfish233":
        return [JITPACK]
    if group.startswith(("androidx.","com.android")):
        return [GOOGLE,CENTRAL,PLUGINS]
    return [CENTRAL,GOOGLE,PLUGINS]


def request(url):
    return urllib.request.urlopen(urllib.request.Request(url,headers={"User-Agent":"DriveBridge-dependency-consistency/1.0"}), timeout=40)


def verify(item):
    key,digest=item
    group,name,version,fname=key
    rel="/".join(urllib.parse.quote(x,safe="") for x in (*group.split("."),name,version,fname))
    errors=[]
    for base in origins(group):
        url=base+rel
        try:
            with request(url+".sha256") as response:
                published=response.read(1024).decode("ascii").strip().split()
            if published and re.fullmatch(r"[0-9a-fA-F]{64}",published[0]):
                actual=published[0].lower()
                return {"coordinate":":".join(key),"expected":digest,"actual":actual,
                        "source":url+".sha256","method":"published-sha256",
                        "status":"MATCH" if actual==digest else "MISMATCH"}
        except (OSError,ValueError,UnicodeError) as exc:
            errors.append(type(exc).__name__)
        try:
            hasher=hashlib.sha256()
            total=0
            with request(url) as response:
                while chunk:=response.read(1024*1024):
                    total+=len(chunk)
                    if total>MAX_BYTES:
                        raise ValueError("artifact exceeds review budget")
                    hasher.update(chunk)
            actual=hasher.hexdigest()
            return {"coordinate":":".join(key),"expected":digest,"actual":actual,
                    "source":url,"method":"refetched-bytes","bytes":total,
                    "status":"MATCH" if actual==digest else "MISMATCH"}
        except (OSError,ValueError) as exc:
            errors.append(type(exc).__name__)
    return {"coordinate":":".join(key),"expected":digest,"status":"UNAVAILABLE","errors":errors}


def main():
    host,launcher,out=map(Path,sys.argv[1:4])
    a,b=parse(host),parse(launcher)
    conflicts=[":".join(k) for k in a.keys() & b.keys() if a[k]!=b[k]]
    assert not conflicts, conflicts
    combined={**a,**b}
    with cf.ThreadPoolExecutor(max_workers=6) as pool:
        rows=list(pool.map(verify, sorted(combined.items())))
    counts={s:sum(r["status"]==s for r in rows) for s in ("MATCH","MISMATCH","UNAVAILABLE")}
    report={"host":len(a),"launcher":len(b),"shared":len(a.keys()&b.keys()),"unique":len(combined),"counts":counts,
            "scope":"Repository digest/byte consistency only; no automatic trust or license approval.", "entries":rows}
    out.write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps({k:v for k,v in report.items() if k!="entries"}),flush=True)
    if counts["MISMATCH"] or counts["UNAVAILABLE"]:
        sys.exit(1)


if __name__=="__main__":
    main()
