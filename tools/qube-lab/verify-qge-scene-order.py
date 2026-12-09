#!/usr/bin/env python3
"""Independent three-scene CarLife content gate. Does not prove Android boot or live provenance."""
import argparse, json, pathlib, subprocess
from PIL import Image, ImageStat

W,H=640,480

def require(condition,message):
    if not condition: raise RuntimeError(message)

def reduce(im):
    return im.convert('L').resize((160,120),Image.Resampling.BOX).tobytes()

def mae(a,b):
    return sum(abs(x-y) for x,y in zip(a,b))/len(a)

def reference(path):
    with Image.open(path) as im:
        require(0<im.width<=2048 and 0<im.height<=2048,'Unsupported reference dimensions')
        scale=min(W/im.width,H/im.height)
        w,h=round(im.width*scale),round(im.height*scale)
        fitted=Image.new('L',(W,H))
        fitted.paste(im.convert('L').resize((w,h),Image.Resampling.BILINEAR),((W-w)//2,(H-h)//2))
        return reduce(fitted), ImageStat.Stat(fitted).stddev[0]>6

def ordered(labels):
    indices=[]
    for i,label in enumerate(labels):
        if len(indices)<3 and label==len(indices):indices.append(i)
    return indices

def verify(stream,sources):
    require(len(sources)==3,'Exactly three chronological source scenes required')
    pairs=[reference(p) for p in sources]
    refs=[p[0] for p in pairs]
    require(sum(p[1] for p in pairs)>=2,'Need two nonuniform reference scenes; blank transition alone is not proof')
    distances=[[round(mae(a,b),3) for b in refs] for a in refs]
    require(all(mae(refs[i],refs[j])>10 for i in range(3) for j in range(i)),'Source scenes are not distinguishable')
    require(0<stream.stat().st_size<=8*1024*1024,'Stream size outside bound')
    meta=json.loads(subprocess.check_output(['ffprobe','-v','error','-select_streams','v:0','-show_entries','stream=codec_name,width,height','-of','json',str(stream)],timeout=20))['streams']
    require(meta==[{'codec_name':'h264','width':W,'height':H}],'Unexpected codec or dimensions')
    raw=subprocess.check_output(['ffmpeg','-v','error','-xerror','-i',str(stream),'-an','-frames:v','120','-pix_fmt','rgb24','-f','rawvideo','pipe:1'],timeout=45)
    size=W*H*3
    require(raw and len(raw)%size==0,'Missing or incomplete decoded frames')
    labels=[];errors=[]
    for i in range(len(raw)//size):
        vector=reduce(Image.frombytes('RGB',(W,H),raw[i*size:(i+1)*size]))
        scores=[mae(vector,ref) for ref in refs]
        best,second,*_=sorted(range(3),key=lambda j:scores[j])
        labels.append(best if scores[best]<=4 and scores[second]-scores[best]>=5 else None)
        errors.append([round(s,3) for s in scores])
    matches=ordered(labels)
    return {'scope':'Three-scene decoded content match; neither live provenance nor stable guest boot is established by this gate','source_names':[p.name for p in sources],'reference_distances':distances,'decoded_frames':len(labels),'matched_source_indices':labels,'ordered_verified_indices':matches,'mean_absolute_luma_errors':errors,'passed':len(matches)==3}

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('stream',type=pathlib.Path);p.add_argument('sources',nargs=3,type=pathlib.Path);p.add_argument('--report',required=True,type=pathlib.Path)
    args=p.parse_args()
    try: report=verify(args.stream,args.sources)
    except (RuntimeError,ValueError,OSError,subprocess.SubprocessError) as exc:
        report={'passed':False,'error':str(exc),'scope':'No ordered content proof'}
    args.report.write_text(json.dumps(report,indent=2)+'\n')
    print(json.dumps({k:v for k,v in report.items() if k not in ('matched_source_indices','mean_absolute_luma_errors')}))
    return 0 if report['passed'] else 1

if __name__=='__main__':raise SystemExit(main())
