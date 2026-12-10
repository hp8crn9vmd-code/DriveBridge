#!/usr/bin/env python3
"""Require three distinct chronological live QGE scenes in the received CarLife H264 stream."""
import json,pathlib,subprocess,sys
from PIL import Image,ImageStat

def require(ok,message):
    if not ok:raise RuntimeError(message)

def reduced(im):return im.convert("L").resize((160,120),Image.Resampling.BOX).tobytes()
def error(a,b):return sum(abs(x-y) for x,y in zip(a,b))/len(a)

def verify(out):
    paths=sorted(out.glob("qge-live-source-*.png"))
    require([p.name for p in paths]==[f"qge-live-source-{i}.png" for i in range(3)],"Expected exactly three chronological source captures")
    refs=[]
    for path in paths:
        with Image.open(path) as im:
            require(0<im.width<=2048 and 0<im.height<=2048,"Unexpected source dimensions")
            scale=min(640/im.width,480/im.height)
            w,h=round(im.width*scale),round(im.height*scale)
            expected=Image.new("L",(640,480))
            expected.paste(im.convert("L").resize((w,h),Image.Resampling.BILINEAR),((640-w)//2,(480-h)//2))
            refs.append((path.name,reduced(expected),ImageStat.Stat(expected).stddev[0]))
    distances=[[round(error(a[1],b[1]),3) for b in refs] for a in refs]
    require(all(r[2]>6 for r in refs),"Uniform source cannot prove live content")
    require(all(error(refs[i][1],refs[j][1])>10 for i in range(3) for j in range(i)),"Source captures are not distinguishable")
    stream=out/"qge-live.h264"
    require(0<stream.stat().st_size<=8*1024*1024,"Unexpected stream size")
    meta=json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0",
        "-show_entries","stream=codec_name,width,height","-of","json",str(stream)],timeout=20))["streams"]
    require(meta==[{"codec_name":"h264","width":640,"height":480}],"Unexpected stream format")
    # Read one beyond the ceiling. Reject overflow rather than silently accepting
    # a truncated prefix, as happened with the former 120-frame limit in run 7.
    raw=subprocess.check_output(["ffmpeg","-v","error","-xerror","-i",str(stream),"-an","-frames:v","301",
        "-pix_fmt","rgb24","-f","rawvideo","pipe:1"],timeout=45)
    size=640*480*3
    require(raw and len(raw)%size==0 and len(raw)//size<=300,"Incomplete decode or frame limit exceeded")
    matches=[];ordered=[];labels=[]
    for i in range(len(raw)//size):
        image=Image.frombytes("RGB",(640,480),raw[i*size:(i+1)*size])
        vector=reduced(image)
        scores=[error(vector,r[1]) for r in refs]
        best,second,*_=sorted(range(3),key=lambda j:scores[j])
        label=best if scores[best]<=4 and scores[second]-scores[best]>=5 else None
        labels.append(label)
        if label is not None:
            matches.append({"source":refs[label][0],"decoded_index":i,"mean_absolute_luma_error":round(scores[label],3)})
        if len(ordered)<3 and label==len(ordered):
            ordered.append(i)
            image.save(out/f"live-decoded-source-{label}.png")
            if label==0:image.save(out/"live-decoded-match.png")
    return {"scope":"Live QGE Binder from foreground disposable nested VM through production encoder and CarLife session to a test transport; no stable boot or physical car proof",
            "source_count":len(refs),"decoded_count":len(labels),"reference_distances":distances,
            "matches":matches,"ordered_verified_indices":ordered,"passed":len(ordered)==3}

def main():
    out=pathlib.Path(sys.argv[1])
    try:report=verify(out)
    except (RuntimeError,ValueError,OSError,subprocess.SubprocessError) as exc:
        report={"passed":False,"error":str(exc)}
    (out/"live-decode-report.json").write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report))
    require(report["passed"],"Three distinct live scenes not verified in order")
    print("LIVE_QGE_BINDER_H264_CONTENT_VERIFIED")

if __name__=="__main__":main()
