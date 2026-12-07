"use strict";
// DB-P02 isolated paired-trial prototype, not an Android collector or certification.
// Numeric fixture IDs refer to local lab definitions, never device serials.
// Five paired trials and 20 samples for p95 are provisional descriptive thresholds.
const metricUnits=Object.freeze({"first_wire_ms":"ms","touch_to_wire_ms":"ms","touch_to_photon_ms":"ms","frame_age_ms":"ms","active_fps":"fps","pss_kib":"KiB","rss_kib":"KiB","cpu_percent":"percent","thermal_status":"level"});
function exact(o,keys){if(!o||typeof o!=="object"||Array.isArray(o)||Object.keys(o).length!==keys.length||!keys.every(k=>Object.prototype.hasOwnProperty.call(o,k)))throw Error("Unexpected fields");}

function int(v,min,max){if(!Number.isSafeInteger(v)||v<min||v>max)throw Error("Invalid integer");}

function choice(v,values){if(!values.includes(v))throw Error("Invalid enum");}

function context(c){
  exact(c,["scenario","metric","transport","api","width","height","fps","bitrate","hardwareFixture","workloadRevision","methodRevision","qualityProfile","powerMode","thermalBand","durationMs"]);
  if(typeof c.scenario!=="string"||!/^B(0[1-9]|1[0-5])$/.test(c.scenario)||!Object.hasOwn(metricUnits,c.metric))throw Error("Unknown scenario or metric");
  choice(c.transport,["USB_AOA","EMULATOR_LOCAL","WIFI"]);
  choice(c.powerMode,["BATTERY","EXTERNAL_POWER"]);
  choice(c.thermalBand,["NORMAL","LIGHT","MODERATE"]);
  for(const [k,min,max] of [["api",1,100],["width",1,16384],["height",1,16384],["fps",1,240],["bitrate",1,1e9],["hardwareFixture",1,1000000],["workloadRevision",1,1000000],["methodRevision",1,1000000],["qualityProfile",1,1000000],["durationMs",1,28800000]])int(c[k],min,max);
  return c;
}

function sameContext(a,b){return Object.keys(a).every(k=>a[k]===b[k]);}

function quantile(values,p){const sorted=[...values].sort((a,b)=>a-b);return sorted[Math.ceil(p*sorted.length)-1];}

function measure(m,metric){
  exact(m,["status","samples","reason"]);
  if(!Array.isArray(m.samples)||m.samples.length>10000)throw Error("Invalid sample count");
  if(m.status==="UNAVAILABLE"){
    if(m.samples.length||!["NOT_OBSERVED","UNSUPPORTED","PERMISSION_DENIED","INCOMPLETE"].includes(m.reason))throw Error("Invalid unavailable observation");
    return {status:m.status,count:0,reason:m.reason,mean:null,p95:null};
  }
  if(m.status!=="MEASURED"||m.reason!==null||m.samples.length===0||!m.samples.every(x=>typeof x==="number"&&Number.isFinite(x)&&x>=0&&x<=1e12))throw Error("Invalid measured observation");
  if(metric==="thermal_status"&&m.samples.some(x=>!Number.isInteger(x)||x>6))throw Error("Invalid thermal level");
  return {status:m.status,count:m.samples.length,reason:null,mean:m.samples.reduce((a,b)=>a+b,0)/m.samples.length,p95:m.samples.length>=20?quantile(m.samples,.95):null};
}

function pairedReport(input){
  exact(input,["schema","referenceBuild","candidateBuild","pairs"]);
  if(input.schema!==2)throw Error("Unknown schema");
  for(const build of [input.referenceBuild,input.candidateBuild])if(typeof build!=="string"||!/^(sha:[a-f0-9]{40}|release:[0-9]{1,4}\.[0-9]{1,4}\.[0-9]{1,4}:[0-9]{1,9})$/.test(build))throw Error("Build reference required");
  if(input.referenceBuild===input.candidateBuild)throw Error("Distinct builds required");
  if(!Array.isArray(input.pairs)||input.pairs.length<1||input.pairs.length>20)throw Error("Pair count out of range");
  const ids=new Set(),rows=[];let first=null,refFirst=0,candFirst=0;
  for(const p of input.pairs){
    exact(p,["trial","order","referenceContext","candidateContext","reference","candidate"]);
    int(p.trial,1,20);if(ids.has(p.trial))throw Error("Duplicate trial");ids.add(p.trial);
    choice(p.order,["REFERENCE_FIRST","CANDIDATE_FIRST"]);
    if(p.order==="REFERENCE_FIRST")refFirst++;else candFirst++;
    const a=context(p.referenceContext),b=context(p.candidateContext);
    if(!sameContext(a,b)||(first&&!sameContext(first,a)))throw Error("Incomparable trial context");
    first=a;
    const reference=measure(p.reference,a.metric),candidate=measure(p.candidate,a.metric);
    const both=reference.status==="MEASURED"&&candidate.status==="MEASURED";
    rows.push({trial:p.trial,order:p.order,reference,candidate,deltaMean:both?candidate.mean-reference.mean:null,deltaP95:both&&reference.p95!==null&&candidate.p95!==null?candidate.p95-reference.p95:null});
  }
  const complete=rows.filter(r=>r.deltaMean!==null);
  const balanced=refFirst>=2&&candFirst>=2&&Math.abs(refFirst-candFirst)<=1;
  const ready=rows.length>=5&&complete.length===rows.length&&balanced;
  const deltas=complete.map(r=>r.deltaMean);
  const tails=complete.filter(r=>r.deltaP95!==null).map(r=>r.deltaP95);
  return {schema:2,referenceBuild:input.referenceBuild,candidateBuild:input.candidateBuild,context:{...first},unit:metricUnits[first.metric],pairs:rows,completePairs:complete.length,orderCounts:{referenceFirst:refFirst,candidateFirst:candFirst},status:ready?"REPEATED_DESCRIPTIVE_ONLY":"INSUFFICIENT_REPEATED_EVIDENCE",medianPairMeanDelta:ready?quantile(deltas,.5):null,medianPairP95Delta:ready&&tails.length===rows.length?quantile(tails,.5):null,directionCounts:{negative:deltas.filter(x=>x<0).length,zero:deltas.filter(x=>x===0).length,positive:deltas.filter(x=>x>0).length},superiority:null,limitation:"Matched declared fixture settings only; independent measurement provenance, equal output quality, safety, regressions and statistical inference require separate evidence."};
}

function selftest(){
  const c={scenario:"B07",metric:"touch_to_wire_ms",transport:"USB_AOA",api:36,width:1280,height:688,fps:30,bitrate:8000000,hardwareFixture:1,workloadRevision:1,methodRevision:1,qualityProfile:1,powerMode:"EXTERNAL_POWER",thermalBand:"NORMAL",durationMs:60000};
  const obs=x=>({status:"MEASURED",samples:Array(20).fill(x),reason:null});
  const pair=i=>({trial:i,order:i%2?"REFERENCE_FIRST":"CANDIDATE_FIRST",referenceContext:{...c},candidateContext:{...c},reference:obs(40),candidate:obs(30)});
  const fixture=()=>({schema:2,referenceBuild:"release:0.8.5:238",candidateBuild:"sha:"+"a".repeat(40),pairs:[1,2,3,4,5].map(pair)});
  let n=0;const ok=v=>{if(!v)throw Error("Assertion failed");n++;};const reject=fn=>{let caught=false;try{fn();}catch{caught=true;}ok(caught);};
  let r=pairedReport(fixture());ok(r.status==="REPEATED_DESCRIPTIVE_ONLY"&&r.medianPairMeanDelta===-10&&r.medianPairP95Delta===-10);
  ok(r.directionCounts.negative===5&&r.superiority===null);
  let f=fixture();f.pairs.pop();ok(pairedReport(f).medianPairMeanDelta===null);
  f=fixture();f.pairs.forEach(p=>p.order="REFERENCE_FIRST");ok(pairedReport(f).status==="INSUFFICIENT_REPEATED_EVIDENCE");
  f=fixture();f.pairs[0].candidate={status:"UNAVAILABLE",samples:[],reason:"NOT_OBSERVED"};ok(pairedReport(f).completePairs===4&&pairedReport(f).medianPairMeanDelta===null);
  f=fixture();f.pairs[0].candidate.samples=[30];ok(pairedReport(f).medianPairP95Delta===null&&pairedReport(f).medianPairMeanDelta===-10);
  f=fixture();f.pairs[0].candidate.samples=[0];ok(pairedReport(f).pairs[0].candidate.mean===0);
  for(const [key,value] of [["hardwareFixture",2],["workloadRevision",2],["methodRevision",2],["qualityProfile",2],["powerMode","BATTERY"],["thermalBand","LIGHT"],["durationMs",1000],["metric","touch_to_photon_ms"],["fps",60]]){
    f=fixture();f.pairs[0].candidateContext[key]=value;reject(()=>pairedReport(f));
  }
  f=fixture();f.pairs[4].trial=1;reject(()=>pairedReport(f));
  f=fixture();f.pairs[0].candidateContext.deviceId="private";reject(()=>pairedReport(f));
  f=fixture();f.pairs[0].candidate.samples=[Infinity];reject(()=>pairedReport(f));
  f=fixture();f.pairs[0].candidate.samples=Array(10001).fill(0);reject(()=>pairedReport(f));
  f=fixture();f.candidateBuild=f.referenceBuild;reject(()=>pairedReport(f));
  f=fixture();f.referenceBuild="private device name";reject(()=>pairedReport(f));
  f=fixture();f.pairs[0].candidate={status:"UNAVAILABLE",samples:[0],reason:"NOT_OBSERVED"};reject(()=>pairedReport(f));
  f=fixture();f.pairs[4].candidateContext.fps=60;f.pairs[4].referenceContext.fps=60;reject(()=>pairedReport(f));
  ok(JSON.stringify(fixture())===JSON.stringify(fixture()));
  return n;
}

if(typeof module!=="undefined"){module.exports={pairedReport,selftest};if(require.main===module)console.log("PASS: "+selftest()+" synthetic paired-trial assertions");}
