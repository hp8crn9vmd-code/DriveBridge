#!/usr/bin/env python3
"""Verify and re-sign the exact upstream adapted companion for authorized local use.
Preserve all functional ZIP entries and compare host and companion certificates.
"""
import argparse, hashlib, pathlib, subprocess, zipfile, os, re, json
p=argparse.ArgumentParser()
for key in ('input','output','host','keystore','apksigner','aapt'):
    p.add_argument('--'+key, type=pathlib.Path, required=True)
a=p.parse_args()
def sha(path): return hashlib.sha256(path.read_bytes()).hexdigest()
def run(*args): return subprocess.check_output([str(x) for x in args], text=True)
assert sha(a.input)=='7cde71424f2d70b505033ee2e246101bc31c66f8de67493e533d5593817aa356', 'Unexpected upstream companion'
def signature(path):
    s=run(a.apksigner,'verify','--verbose','--print-certs',path)
    pins={m.lower() for m in re.findall(r'(?im)^\s*Signer\s*#?\d+[^\n]*?certificate SHA-256 digest:\s*([0-9a-f]{64})\s*
signature(a.input)
host_pin,_=signature(a.host)
for k in ('KEY_ALIAS','STORE_PASSWORD','KEY_PASSWORD'):
    assert os.environ.get(k), 'Missing signing variable '+k
run(a.apksigner,'sign','--ks',a.keystore,'--ks-key-alias',os.environ['KEY_ALIAS'],
    '--ks-pass','env:STORE_PASSWORD','--key-pass','env:KEY_PASSWORD','--out',a.output,a.input)
pin,report=signature(a.output)
assert pin==host_pin, 'Host and companion signatures differ'
def payload(path):
    with zipfile.ZipFile(path) as z:
        return {i.filename:hashlib.sha256(z.read(i)).hexdigest() for i in z.infolist()
                if not i.is_dir() and not re.fullmatch(r'META-INF/(MANIFEST\.MF|[^/]+\.(SF|RSA|DSA|EC))',i.filename,re.I)}
assert payload(a.input)==payload(a.output), 'Companion functional payload changed'
badging=run(a.aapt,'dump','badging',a.output)
assert "package: name='ru.drivedeck.headswap'" in badging
assert "versionCode='334'" in badging
manifest=run(a.aapt,'dump','xmltree',a.output,'AndroidManifest.xml')
assert 'com.headswap.desk.permission.EMBED_DISPLAY' in manifest
print(json.dumps({'source_sha256':sha(a.input),'signed_sha256':sha(a.output),'host_certificate_sha256':host_pin,
                  'payload_identical':True,'same_signer':True,'package':'ru.drivedeck.headswap','code':334,
                  'companion_debuggable':'application-debuggable' in badging,'runtime':'not tested'},indent=2))
,s)}
    if len(pins)!=1:
        raise RuntimeError('Expected exactly one distinct signer certificate; public verification output: '+s)
    return next(iter(pins)),s
signature(a.input)
host_pin,_=signature(a.host)
for k in ('KEY_ALIAS','STORE_PASSWORD','KEY_PASSWORD'):
    assert os.environ.get(k), 'Missing signing variable '+k
run(a.apksigner,'sign','--ks',a.keystore,'--ks-key-alias',os.environ['KEY_ALIAS'],
    '--ks-pass','env:STORE_PASSWORD','--key-pass','env:KEY_PASSWORD','--out',a.output,a.input)
pin,report=signature(a.output)
assert pin==host_pin, 'Host and companion signatures differ'
def payload(path):
    with zipfile.ZipFile(path) as z:
        return {i.filename:hashlib.sha256(z.read(i)).hexdigest() for i in z.infolist()
                if not i.is_dir() and not re.fullmatch(r'META-INF/(MANIFEST\.MF|[^/]+\.(SF|RSA|DSA|EC))',i.filename,re.I)}
assert payload(a.input)==payload(a.output), 'Companion functional payload changed'
badging=run(a.aapt,'dump','badging',a.output)
assert "package: name='ru.drivedeck.headswap'" in badging
assert "versionCode='334'" in badging
manifest=run(a.aapt,'dump','xmltree',a.output,'AndroidManifest.xml')
assert 'com.headswap.desk.permission.EMBED_DISPLAY' in manifest
print(json.dumps({'source_sha256':sha(a.input),'signed_sha256':sha(a.output),'host_certificate_sha256':host_pin,
                  'payload_identical':True,'same_signer':True,'package':'ru.drivedeck.headswap','code':334,
                  'companion_debuggable':'application-debuggable' in badging,'runtime':'not tested'},indent=2))
