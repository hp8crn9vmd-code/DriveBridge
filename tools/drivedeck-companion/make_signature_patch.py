#!/usr/bin/env python3
"""Build an offline signature-only patch. No original APK payload is redistributed."""
import argparse, base64, hashlib, json, pathlib, struct, zipfile
p=argparse.ArgumentParser()
p.add_argument('--source',type=pathlib.Path,required=True)
p.add_argument('--signed',type=pathlib.Path,required=True)
p.add_argument('--out',type=pathlib.Path,required=True)
a=p.parse_args()
old=a.source.read_bytes(); new=a.signed.read_bytes()
def sha(x): return hashlib.sha256(x).hexdigest()
def bounds(blob,i):
    n,e=struct.unpack_from('<HH',blob,i.header_offset+26)
    start=i.header_offset+30+n+e
    return start,start+i.compress_size
with zipfile.ZipFile(a.source) as source, zipfile.ZipFile(a.signed) as target:
    orig={i.filename:i for i in source.infolist()}
    blocks=[]
    for i in target.infolist():
        if i.is_dir() or i.filename.startswith('META-INF/'):
            continue
        assert i.filename in orig, 'Unexpected payload entry '+i.filename
        x,y=bounds(old,orig[i.filename]); u,v=bounds(new,i)
        assert old[x:y]==new[u:v], 'Compressed payload changed '+i.filename
        blocks.append((u,v,x,y))
    ops=[];cursor=0;literal_bytes=0
    for u,v,x,y in sorted(blocks):
        assert cursor<=u
        if cursor<u:
            literal=new[cursor:u];literal_bytes+=len(literal)
            ops.append({'data':base64.b64encode(literal).decode()})
        ops.append({'copy':[x,y-x]})
        cursor=v
    if cursor<len(new):
        literal=new[cursor:];literal_bytes+=len(literal)
        ops.append({'data':base64.b64encode(literal).decode()})
assert literal_bytes<65536, 'Patch would contain too much literal data'
reconstructed=b''.join(old[o['copy'][0]:o['copy'][0]+o['copy'][1]] if 'copy' in o else base64.b64decode(o['data']) for o in ops)
assert reconstructed==new
patch={'schema':1,'source_sha256':sha(old),'output_sha256':sha(new),'source_size':len(old),'output_size':len(new),'output_name':'DriveDeck-DriveBridge-0.6.9-code334.apk','ops':ops}
a.out.mkdir(parents=True,exist_ok=True)
(a.out/'signature-patch.json').write_text(json.dumps(patch,separators=(',',':')))
html='''<!doctype html><html lang="en"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DriveBridge companion signature patch</title>
<style>body{font:17px system-ui;max-width:640px;margin:32px auto;padding:0 18px;line-height:1.55}button,input{font:inherit;margin:12px 0;max-width:100%}button{padding:12px}#status{white-space:pre-wrap;overflow-wrap:anywhere}</style>
<h1>DriveDeck for DriveBridge</h1><p>This offline tool applies only the production signature and ZIP metadata to the exact upstream adapted code334 APK. No application payload is bundled. Both input and output are checked against SHA-256.</p>
<p><a href="https://github.com/SadykovIV/headswap_desk/releases/download/v0.6.13/DriveDeck-HeadSwap-0.6.9-code334.apk">Download the original adapted APK</a>. Then select that file below. The file remains on your device.</p>
<input type="file" id="file" accept=".apk,application/vnd.android.package-archive"><br><button id="run">Create verified DriveBridge companion APK</button><p id="status" role="status"></p>
<script>const patch=PATCH_DATA;
const status=document.getElementById('status'), button=document.getElementById('run');
async function digest(bytes){return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes)),b=>b.toString(16).padStart(2,'0')).join('')}
button.onclick=async()=>{button.disabled=true;try{
const file=document.getElementById('file').files[0];if(!file)throw Error('Choose the original adapted APK first.');
if(!globalThis.crypto?.subtle)throw Error('Open this file in a browser that supports local SHA-256.');
const old=new Uint8Array(await file.arrayBuffer());
if(old.length!==patch.source_size||await digest(old)!==patch.source_sha256)throw Error('Wrong source APK or corrupted download.');
const out=new Uint8Array(patch.output_size);let cursor=0;
for(const op of patch.ops){const b=op.copy?old.subarray(op.copy[0],op.copy[0]+op.copy[1]):Uint8Array.from(atob(op.data),c=>c.charCodeAt(0));out.set(b,cursor);cursor+=b.length;}
if(cursor!==out.length||await digest(out)!==patch.output_sha256)throw Error('Output verification failed.');
const url=URL.createObjectURL(new Blob([out],{type:'application/vnd.android.package-archive'}));const link=document.createElement('a');link.href=url;link.download=patch.output_name;link.textContent='Download verified companion APK';status.textContent='SHA-256 verified. ';status.appendChild(link);link.click();
}catch(e){status.textContent=e.message;}finally{button.disabled=false;}};
</script></html>'''
(a.out/'DriveDeck-DriveBridge-0.6.9-code334.html').write_text(html.replace('PATCH_DATA',json.dumps(patch,separators=(',',':'))))
print(json.dumps({'source_sha256':sha(old),'output_sha256':sha(new),'patch_literal_bytes':literal_bytes,'reconstructed_exact':True}))
