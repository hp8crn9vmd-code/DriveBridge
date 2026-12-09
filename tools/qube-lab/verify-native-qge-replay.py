#!/usr/bin/env python3
"""Verify pinned native guest image replay with independent decoder and ordered content matching."""
import hashlib,json,pathlib,subprocess,sys
from PIL import Image
SOURCES=[
 ("native-frame-1-gen-1006.png","4d604f29e8cdf538f62ad2fe07cda243dc87c0a1313b997de9a2e1bb408e768b"),
 ("native-frame-4-gen-1748.png","e1849a9fdd931ae97a24c1d085e345eaec5683052ac956cac3c770a987eb0d39"),
 ("native-frame-2-gen-1051.png","5ceef8f51ba7187e383c8194f9e35ec2b415c45e9e3e173a53c0b08ee7d7d4ab"),
]
WIDTH,HEIGHT=640,480
def reduced(im):
    return im.convert("L").resize((160,120),Image.Resampling.BOX).tobytes()
def mae(a,b):return sum(abs(x-y) for x,y in zip(a,b))/len(a)
def inputs(src,dst):
    dst.mkdir(exist_ok=True,parents=True)
    references=[]
    for i,(name,digest) in enumerate(SOURCES):
        data=(src/name).read_bytes()
        assert hashlib.sha256(data).hexdigest()==digest,"Source digest mismatch"
        (dst/f"input-{i}.png").write_bytes(data)
        with Image.open(src/name) as im:
            assert im.size==(1280,800)
            expected=Image.new("L",(WIDTH,HEIGHT))
            expected.paste(im.convert("L").resize((640,400),Image.Resampling.BILINEAR),(0,40))
            references.append(reduced(expected))
    distances=[[round(mae(a,b),3) for b in references] for a in references]
    assert min(distances[i][j] for i in range(3) for j in range(3) if i!=j)>10
    (dst/"source-manifest.json").write_text(json.dumps({"artifact_id":16266941696,"run_id":48264099994,
        "sources":SOURCES,"reference_distances":distances},indent=2)+"\n")
    return references
def verify(src,dst,stream):
    refs=inputs(src,dst)
    assert 0<stream.stat().st_size<=8*1024*1024
    meta=json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0",
        "-show_entries","stream=codec_name,width,height","-of","json",str(stream)],timeout=20))["streams"][0]
    assert meta=={"codec_name":"h264","width":WIDTH,"height":HEIGHT},meta
    raw=subprocess.check_output(["ffmpeg","-v","error","-xerror","-i",str(stream),"-an","-frames:v","100",
        "-pix_fmt","rgb24","-f","rawvideo","pipe:1"],timeout=45)
    size=WIDTH*HEIGHT*3
    assert raw and len(raw)%size==0
    matches=[];scores=[];ordered=[];expected_index=0
    for i in range(len(raw)//size):
        im=Image.frombytes("RGB",(WIDTH,HEIGHT),raw[i*size:(i+1)*size])
        vector=reduced(im);dist=[mae(vector,ref) for ref in refs]
        order=sorted(range(3),key=lambda j:dist[j])
        best=order[0]
        # Require a low absolute error and separation from all other sources.
        label=best if dist[best]<=4.0 and dist[order[1]]-dist[best]>=5.0 else None
        matches.append(label);scores.append([round(v,3) for v in dist])
        if expected_index<3 and label==expected_index:
            # Letterbox is expected to be nearly black after lossy encoding.
            top=im.crop((0,0,WIDTH,30)).convert("L")
            bottom=im.crop((0,450,WIDTH,480)).convert("L")
            assert max(top.getextrema()[1],bottom.getextrema()[1])<=20
            im.save(dst/f"decoded-source-{label}.png")
            ordered.append(i);expected_index+=1
    ok=expected_index==3
    report={"scope":"Replay of pinned QEMU native boot frames into real DriveBridge MediaCodec; not live VM connection",
        "stream":meta,"decoded_frames":len(matches),"matched_source_indices":matches,
        "mean_absolute_luma_errors":scores,"ordered_verified_indices":ordered,"passed":ok}
    (dst/"replay-report.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report))
    assert ok,"Expected three distinct native frames in order"
    print("NATIVE_QGE_REPLAY_H264_CONTENT_VERIFIED")
if __name__=="__main__":
    src=pathlib.Path(sys.argv[1]);dst=pathlib.Path(sys.argv[2])
    if len(sys.argv)==3:inputs(src,dst)
    else:verify(src,dst,pathlib.Path(sys.argv[3]))
