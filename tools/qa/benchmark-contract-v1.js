"use strict";
// DB-P02 standalone benchmark contract prototype; synthetic fixtures only.
// No Android integration, automatic collection or export. Nearest-rank percentiles.
const metrics=Object.freeze({"first_wire_ms":"ms","touch_to_wire_ms":"ms","touch_to_photon_ms":"ms","frame_age_ms":"ms","active_fps":"fps","pss_kib":"KiB","rss_kib":"KiB","cpu_percent":"percent","thermal_status":"level"});
const reasons=Object.freeze(["NOT_OBSERVED","UNSUPPORTED","PERMISSION_DENIED","INCOMPLETE"]);
function validate(record) {
  const exact=(o,keys)=>{if(!o||typeof o!=="object"||Array.isArray(o)||Object.keys(o).length!==keys.length||!keys.every(k=>Object.prototype.hasOwnProperty.call(o,k)))throw Error("Unexpected record fields");};
  exact(record,["schema","scenario","context","metric","status","samples","reason"]);
  if(record.schema!==1||!/^B(0[1-9]|1[0-5])$/.test(record.scenario)||typeof record.scenario!=="string")throw Error("Unknown schema or scenario");
  const c=record.context;
  exact(c,["transport","api","width","height","requestedFps","targetBitrate","fixtureRevision"]);
  if(!["USB_AOA","EMULATOR_LOCAL","WIFI"].includes(c.transport))throw Error("Unknown transport");
  for(const [k,min,max] of [["api",1,100],["width",1,16384],["height",1,16384],["requestedFps",1,240],["targetBitrate",1,1000000000],["fixtureRevision",1,1000000]])if(!Number.isSafeInteger(c[k])||c[k]<min||c[k]>max)throw Error("Invalid context");
  if(typeof record.metric!=="string"||!Object.prototype.hasOwnProperty.call(metrics,record.metric))throw Error("Unknown metric");
  if(!Array.isArray(record.samples)||record.samples.length>10000)throw Error("Invalid sample count");
  if(record.status==="UNAVAILABLE"){
    if(record.samples.length!==0||!reasons.includes(record.reason))throw Error("Unavailable metric requires reason and no samples");
  }else if(record.status==="MEASURED"){
    if(record.reason!==null||record.samples.length===0||!record.samples.every(v=>typeof v==="number"&&Number.isFinite(v)&&v>=0&&v<=1e12))throw Error("Invalid measured samples");
  }else throw Error("Unknown measurement status");
  return record;
}

function summarize(record){
  validate(record);
  const result={schema:1,scenario:record.scenario,context:{...record.context},metric:record.metric,unit:metrics[record.metric],status:record.status,reason:record.reason,count:record.samples.length};
  if(record.status==="UNAVAILABLE")return {...result,mean:null,min:null,max:null,p50:null,p95:null};
  const sorted=[...record.samples].sort((a,b)=>a-b);
  const rank=p=>sorted[Math.ceil(p*sorted.length)-1];
  return {...result,mean:sorted.reduce((a,b)=>a+b,0)/sorted.length,min:sorted[0],max:sorted[sorted.length-1],p50:rank(.5),p95:rank(.95)};
}

function compare(reference,candidate){
  const a=summarize(reference),b=summarize(candidate);
  if(a.metric!==b.metric||a.scenario!==b.scenario||Object.keys(a.context).some(k=>a.context[k]!==b.context[k]))throw Error("Incomparable benchmark context");
  const result={reference:a,candidate:b,deltaMean:null,deltaP95:null};
  if(a.status==="MEASURED"&&b.status==="MEASURED"){result.deltaMean=b.mean-a.mean;result.deltaP95=b.p95-a.p95;}
  return result;
}

function selftest(){
  const base={schema:1,scenario:"B07",context:{transport:"USB_AOA",api:36,width:1280,height:688,requestedFps:30,targetBitrate:8000000,fixtureRevision:1},metric:"touch_to_wire_ms",status:"MEASURED",samples:[0,10,20,30,40],reason:null};
  let passed=0;const check=(condition)=>{if(!condition)throw Error("Assertion failed");passed++;};const rejects=(fn)=>{let caught=false;try{fn();}catch(e){caught=true;}check(caught);};
  const s=summarize(base);check(s.mean===20&&s.p50===20&&s.p95===40&&s.count===5);
  check(summarize({...base,samples:[0]}).mean===0);
  const missing={...base,status:"UNAVAILABLE",samples:[],reason:"NOT_OBSERVED"};
  check(summarize(missing).mean===null&&summarize(missing).count===0);
  check(compare(base,missing).deltaMean===null);
  check(compare(base,{...base,samples:[0,5,10,15,20]}).deltaMean===-10);
  rejects(()=>validate({...base,packageName:"private"}));
  rejects(()=>validate({...base,context:{...base.context,deviceId:"private"}}));
  rejects(()=>validate({...base,samples:[NaN]}));
  rejects(()=>validate({...base,samples:[-1]}));
  rejects(()=>validate({...base,samples:[]}));
  rejects(()=>validate({...base,samples:Array(10001).fill(1)}));
  rejects(()=>validate({...missing,samples:[0]}));
  rejects(()=>compare(base,{...base,metric:"touch_to_photon_ms"}));
  rejects(()=>compare(base,{...base,context:{...base.context,requestedFps:60}}));
  rejects(()=>compare(base,{...base,scenario:"B06"}));
  rejects(()=>validate({...base,metric:"__proto__"}));
  rejects(()=>validate({...base,reason:"private error text"}));
  check(base.samples.join(",")==="0,10,20,30,40");
  return passed;
}

if(typeof module!=="undefined"){module.exports={validate,summarize,compare,selftest};if(require.main===module)console.log("PASS: "+selftest()+" synthetic assertions");}
