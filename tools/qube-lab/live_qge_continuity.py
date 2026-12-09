#!/usr/bin/env python3
"""Separate actual image transfer from ordered, visibly changing live-frame transfer.

Run on the extracted live QGE evidence directory. Never infer guest boot,
continuous delivery, real-time performance or physical phone compatibility.
"""
import json
import pathlib
import subprocess
import sys
import unittest


def mae(a,b):
    if not a or len(a)!=len(b):
        raise ValueError("Invalid luminance vectors")
    return sum(abs(x-y) for x,y in zip(a,b))/len(a)


def assess(sources, decoded):
    """Sources: (name, luma vector, content stddev). Decoded: ordered vectors."""
    if not 1<=len(sources)<=3 or not 1<=len(decoded)<=120:
        raise ValueError("Unexpected evidence count")
    matches=[]
    # Choose distinct source contents; minor animation or codec noise is not new content.
    distinct=[]
    for name,vector,variation in sources:
        if variation>6 and all(mae(vector,prior[1])>=10 for prior in distinct):
            distinct.append((name,vector,variation))
    for i,vector in enumerate(decoded):
        ranked=sorted((mae(vector,ref),j) for j,(_,ref,_) in enumerate(distinct))
        if not ranked:
            continue
        score,j=ranked[0]
        if score<=4 and (len(ranked)==1 or ranked[1][0]-score>=5):
            matches.append({"source":distinct[j][0],"source_order":j,
                            "decoded_index":i,"luma_mae":round(score,3)})
    # Each distinct source must have a corresponding later decoded frame.
    ordered=[]
    for match in matches:
        if match["source_order"]==len(ordered):
            ordered.append(match)
    image_verified=bool(matches)
    changing_frames_verified=len(distinct)>=2 and len(ordered)==len(distinct)
    return {"image_transfer_verified":image_verified,
            "distinct_ordered_content_verified":changing_frames_verified,
            "classification":("ORDERED_DISTINCT_CONTENT_VERIFIED" if changing_frames_verified
                else "SINGLE_IMAGE_TRANSFER_VERIFIED" if image_verified else "NOT_VERIFIED"),
            "source_count":len(sources),"distinct_nonuniform_sources":len(distinct),
            "decoded_count":len(decoded),"ordered_matches":ordered,"matches":matches,
            "scope":"Content proof only; not stable boot, frame rate, latency or vehicle operation"}


def verify(out):
    from PIL import Image,ImageStat
    def reduced(im):
        return im.convert("L").resize((160,120),Image.Resampling.BOX).tobytes()
    sources=[]
    files=sorted(out.glob("qge-live-source-*.png"))
    if not 1<=len(files)<=3 or [p.name for p in files]!=[f"qge-live-source-{i}.png" for i in range(len(files))]:
        raise ValueError("Unexpected source names")
    for path in files:
        if not 0<path.stat().st_size<=20*1024*1024:
            raise ValueError("Source image size")
        with Image.open(path) as im:
            if not 0<im.width<=2048 or not 0<im.height<=2048:
                raise ValueError("Invalid dimensions")
            scale=min(640/im.width,480/im.height)
            w,h=round(im.width*scale),round(im.height*scale)
            expected=Image.new("L",(640,480))
            expected.paste(im.convert("L").resize((w,h),Image.Resampling.BILINEAR),((640-w)//2,(480-h)//2))
            sources.append((path.name,reduced(expected),ImageStat.Stat(expected).stddev[0]))
    stream=out/"qge-live.h264"
    if not 0<stream.stat().st_size<=8*1024*1024:
        raise ValueError("Invalid stream size")
    info=json.loads(subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0",
        "-show_entries","stream=codec_name,width,height","-of","json",str(stream)],timeout=20))
    if info["streams"]!=[{"codec_name":"h264","width":640,"height":480}]:
        raise ValueError("Unexpected H264 stream")
    raw=subprocess.check_output(["ffmpeg","-v","error","-xerror","-i",str(stream),"-an","-sn",
        "-frames:v","120","-pix_fmt","gray","-f","rawvideo","pipe:1"],timeout=35)
    size=640*480
    if not raw or len(raw)%size:
        raise ValueError("Incomplete decoded frames")
    decoded=[reduced(Image.frombytes("L",(640,480),raw[i:i+size])) for i in range(0,len(raw),size)]
    result=assess(sources,decoded)
    (out/"live-continuity-report.json").write_text(json.dumps(result,indent=2)+"\n")
    print(json.dumps(result))
    return 0 if result["distinct_ordered_content_verified"] else 2


class Tests(unittest.TestCase):
    A=bytes([0,100,0,100])*10
    B=bytes([100,0,100,0])*10
    C=bytes([200,200,0,0])*10
    def src(self,*vectors):
        return [(str(i),v,50) for i,v in enumerate(vectors)]
    def test_ordered(self):
        self.assertTrue(assess(self.src(self.A,self.B,self.C),[self.A,self.A,self.B,self.C])["distinct_ordered_content_verified"])
    def test_single(self):
        r=assess(self.src(self.A),[self.A]*5)
        self.assertTrue(r["image_transfer_verified"])
        self.assertFalse(r["distinct_ordered_content_verified"])
    def test_repeated_source(self):
        self.assertFalse(assess(self.src(self.A,self.A),[self.A]*3)["distinct_ordered_content_verified"])
    def test_reverse(self):
        self.assertFalse(assess(self.src(self.A,self.B),[self.B,self.A])["distinct_ordered_content_verified"])
    def test_missing_source(self):
        self.assertFalse(assess(self.src(self.A,self.B,self.C),[self.A,self.C])["distinct_ordered_content_verified"])
    def test_blank(self):
        self.assertFalse(assess([("blank",bytes(40),0)],[bytes(40)])["image_transfer_verified"])
    def test_mismatch(self):
        self.assertFalse(assess(self.src(self.A),[self.B])["image_transfer_verified"])
    def test_small_change(self):
        near=bytes(x+1 for x in self.A)
        self.assertFalse(assess(self.src(self.A,near),[self.A,near])["distinct_ordered_content_verified"])


if __name__=="__main__":
    if sys.argv[1:]==["--self-test"]:
        unittest.main(argv=[__file__],verbosity=2)
    else:
        sys.exit(verify(pathlib.Path(sys.argv[1])))
