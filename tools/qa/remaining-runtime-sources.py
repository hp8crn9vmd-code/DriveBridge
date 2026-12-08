#!/usr/bin/env python3
"""Inspect remaining binary-bearing runtime publications without rebuilding."""
import concurrent.futures
import importlib.util
import json
import sys
from pathlib import Path

spec = importlib.util.spec_from_file_location('runtime', Path(__file__).with_name('runtime-publications.py'))
runtime = importlib.util.module_from_spec(spec)
spec.loader.exec_module(runtime)
PRIOR_SHA = 'c9fb968a767821be4b61d8487c76432f4bd82e89a89272b0cefc55f8084c76a7'
ANNOTATIONS = 'org.jetbrains:annotations:13.0'

def main(report_path, prior_path, output_path):
    report = runtime.checked(report_path,runtime.pub.PIN)
    prior = runtime.checked(prior_path,PRIOR_SHA)
    binary_coords = {r['coordinate'].rsplit(':',1)[0] for r in prior['binaries']
                     if r['status']=='MATCH_INSPECTED'}
    if len(prior['binaries']) != 32 or len(binary_coords)!=32:
        raise ValueError('Unexpected prior binary coverage')
    previous = {r['coordinate'] for r in prior['sources']
                if r['status']=='SOURCE_ARCHIVE_INSPECTED'}
    if len(previous)!=16:
        raise ValueError('Unexpected prior source coverage')
    needed = binary_coords - previous - {ANNOTATIONS}
    if len(needed)!=16:
        raise ValueError('Unexpected remaining source scope: '+str(len(needed)))
    items=[i for i in runtime.pub.plan(report) if i[0] in needed]
    if {i[0] for i in items} != needed:
        raise ValueError('Incomplete plan')
    output=Path(output_path)
    for name in ('notices','sources'):
        (output/name).mkdir(parents=True,exist_ok=True)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        rows=list(pool.map(lambda item:runtime.source_inspect(item,output),items))
    counts={s:sum(r['status']==s for r in rows) for s in sorted({r['status'] for r in rows})}
    result={'scope':'published source archive availability, not corresponding source certification',
            'binary_coordinates':sorted(binary_coords),
            'previous_binary_source_coordinates':sorted(binary_coords & previous),
            'annotations_13_previously_inspected':ANNOTATIONS in binary_coords,
            'requested':len(items),'counts':counts,'entries':rows}
    (output/'remaining-runtime-sources.json').write_text(json.dumps(result,indent=2)+'\n')
    print(json.dumps(counts,sort_keys=True),flush=True)

if __name__=='__main__':
    main(*sys.argv[1:])
