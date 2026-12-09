#!/usr/bin/env python3
"""Independent content proof of live QGE Binder input to production MediaCodec."""
import json,pathlib,subprocess,sys
from PIL import Image,ImageStat
out=pathlib.Path(sys.argv[1])
def reduced(im):return im.convert("L").resize((160,120),Image.Resampling.BOX).tobytes()
def error(a,b):return sum(abs(x-y) for x,y in zip(a,b))/len(a)
refs=[]
for path in sorted(out.glob("qge-live-source-*.png")):
    with Image.open(path) as im:
        assert 0<im.width<=2048 and 0<im.height<=2048
        scale=min(640/im.width,480/im.height)
        w,h=round(im.width*scale),round(im.height*scale)
        expected=Image.new("L",(640,480))
        expected.paste(im.convert("L").resize((w,h),Image.Resampling.BILINEAR),((640-w)//2,(480-h)//2))
        refs.append((path.name,reduced(expected),ImageStat.Stat(expected).stddev[0]))
assert 1<=len(refs)<=3
stream=out/"qge-live.h264"
assert 0<stream.stat().st_size<=8*1024*1024
meta=json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0",
    "-show_entries","stream=codec_name,width,height","-of","json",str(stream)],timeout=20))["streams"][0]
assert meta=={"codec_name":"h264","width":640,"height":480}
raw=subprocess.check_output(["ffmpeg","-v","error","-xerror","-i",str(stream),"-an","-frames:v","120",
    "-pix_fmt","rgb24","-f","rawvideo","pipe:1"],timeout=35)
size=640*480*3
assert raw and len(raw)%size==0
matches=[]
for i in range(len(raw)//size):
    image=Image.frombytes("RGB",(640,480),raw[i*size:(i+1)*size])
    vector=reduced(image)
    for name,ref,variation in refs:
        score=error(vector,ref)
        if variation>6 and score<=4:
            matches.append({"source":name,"decoded_index":i,"mean_absolute_luma_error":round(score,3)})
            if not (out/"live-decoded-match.png").exists():image.save(out/"live-decoded-match.png")
report={"scope":"Live QGE Binder from foreground disposable nested VM to production encoder; no full guest boot, phone or vehicle proof",
        "source_count":len(refs),"decoded_count":len(raw)//size,"matches":matches,"passed":bool(matches)}
(out/"live-decode-report.json").write_text(json.dumps(report,indent=2)+"\n")
print(json.dumps(report))
assert matches,"No nonuniform live input matched decoded H264"
print("LIVE_QGE_BINDER_H264_CONTENT_VERIFIED")
