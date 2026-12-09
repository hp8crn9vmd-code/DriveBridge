#!/usr/bin/env python3
"""Independently decode the LAB H.264 stream and verify pixel content, not timestamps."""
import json
import pathlib
import subprocess
import sys
import unittest

WIDTH, HEIGHT = 640, 480
FRAME_BYTES = WIDTH * HEIGHT * 3

def classify(rgb):
    if len(rgb) != FRAME_BYTES:
        raise ValueError("Wrong decoded frame size")
    def color(x,y):
        offset=(y*WIDTH+x)*3
        return rgb[offset:offset+3]
    center=[color(x,y) for x,y in ((320,240),(240,160),(400,320))]
    top=[color(x,20) for x in (100,320,540)]
    bottom=[color(x,460) for x in (100,320,540)]
    if not all(max(c)<40 for c in top+bottom):
        return "invalid-letterbox"
    if all(r>170 and g<80 and b<80 for r,g,b in center):
        return "red"
    if all(g>170 and r<80 and b<80 for r,g,b in center):
        return "green"
    return "other"

def verify(path, out):
    if not 0<path.stat().st_size<=8*1024*1024:
        raise RuntimeError("Invalid encoded input size")
    metadata=subprocess.check_output(["ffprobe","-v","error","-select_streams","v:0",
        "-show_entries","stream=codec_name,width,height","-of","json",str(path)],timeout=20)
    stream=json.loads(metadata)["streams"][0]
    if stream!={"codec_name":"h264","width":WIDTH,"height":HEIGHT}:
        raise RuntimeError("Unexpected encoded stream: "+str(stream))
    decoded=subprocess.check_output(["ffmpeg","-v","error","-xerror","-i",str(path),
        "-an","-sn","-frames:v","120","-pix_fmt","rgb24","-f","rawvideo","pipe:1"],timeout=45)
    if not decoded or len(decoded)%FRAME_BYTES:
        raise RuntimeError("Incomplete decoded frame stream")
    classes=[classify(decoded[i:i+FRAME_BYTES]) for i in range(0,len(decoded),FRAME_BYTES)]
    ok="red" in classes and "green" in classes and classes.index("red")<classes.index("green") and "invalid-letterbox" not in classes
    report={"stream":stream,"decoded_frames":len(classes),"frame_classes":classes,
            "red_then_green_with_letterbox":ok,"scope":"synthetic bitmap input; no guest boot or vehicle proof"}
    out.write_text(json.dumps(report,indent=2)+"\n")
    print(json.dumps(report))
    if not ok:raise RuntimeError("Encoded pixel content did not match expected red-to-green transition")
    print("GUEST_BITMAP_H264_DECODED_CONTENT_VERIFIED")

class Tests(unittest.TestCase):
    def frame(self,color):
        return bytes(WIDTH*80*3)+bytes(color)*(WIDTH*320)+bytes(WIDTH*80*3)
    def test_red(self):self.assertEqual(classify(self.frame((255,0,0))),"red")
    def test_green(self):self.assertEqual(classify(self.frame((0,255,0))),"green")
    def test_stretched(self):self.assertEqual(classify(bytes((255,0,0))*(WIDTH*HEIGHT)),"invalid-letterbox")
    def test_short(self):
        with self.assertRaises(ValueError):classify(b"")
if __name__=="__main__":
    if sys.argv[1:]==["--self-test"]:unittest.main(argv=[__file__])
    else:verify(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]))
