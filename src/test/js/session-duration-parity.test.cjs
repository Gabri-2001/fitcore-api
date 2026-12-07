const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const dir=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const summary=require(path.join(dir,'plan-session-summary.js'));
const fixtures=require('../resources/session-duration-parity.json');
const app=fs.readFileSync(path.join(dir,'app.js'),'utf8');
// Read the existing editor's actual pattern groups rather than re-declaring them in the test.
const start=app.indexOf('restCategoryFor:variantCode=>');
assert.ok(start>=0);
const block=app.slice(start,app.indexOf("return 'GENERAL';",start));
function members(name){
 const found=block.match(new RegExp('const '+name+'=new Set\\(\\[([\\s\\S]*?)\\]\\)'));
 assert.ok(found,name);
 return new Set([...found[1].matchAll(/'([^']+)'/g)].map(m=>m[1]));
}
const compound=members('compound'),isolation=members('isolation');
for(const f of fixtures)test('shared duration parity: '+f.name,()=>{
 const rows=f.exercises.map((e,i)=>({
    exerciseVariantCode:String(i),sets:e.sets,countingMode:e.countingMode,restSeconds:e.restSeconds,
    ...(e.unit==='SECONDS'?{targetDurationSeconds:e.min,targetDurationMaxSeconds:e.max}:{reps:e.min,repsMax:e.max})
 }));
 const circuits=new Map();
 for(const e of f.exercises)if(e.circuitKey!=null&&!circuits.has(e.circuitKey))circuits.set(e.circuitKey,{rounds:e.sets});
 const r=summary.summarize(rows,code=>f.exercises[Number(code)].unit,{
    stationCircuits:f.exercises.map(e=>circuits.get(e.circuitKey)||null),circuitRest:f.circuitRest,
    cardioBlocks:f.cardio.map(c=>({durationMinSeconds:c.minSeconds,durationMaxSeconds:c.maxSeconds})),
    restCategoryFor:code=>{const p=f.exercises[Number(code)].pattern;return compound.has(p)?'COMPOUND':isolation.has(p)?'ISOLATION':'GENERAL'}
 });
 assert.equal(r.missingTargets,false);
 assert.deepEqual([r.lowerSeconds,r.upperSeconds,r.assumedRestPeriods,r.configuredRestPeriods],f.expected.slice(0,4));
});
