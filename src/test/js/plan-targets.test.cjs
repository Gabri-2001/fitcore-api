'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const dir=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const targets=require(path.join(dir,'plan-targets.js'));
const duration=require(path.join(dir,'plan-duration-input.js'));
test('legacy targets, valid ranges and zero RIR',()=>{
 assert.equal(targets.valid({reps:10},false),true);
 assert.equal(targets.valid({reps:8,repsMax:12,targetRirMin:0,targetRirMax:2},false),true);
 assert.equal(targets.label({reps:8,repsMax:12,targetRirMin:3,targetRirMax:4},false,duration.format),'8–12 reps · RIR 3–4');
 assert.equal(targets.label({targetDurationSeconds:20,targetDurationMaxSeconds:30},true,duration.format),'00:00:20–00:00:30');
});
test('rejects invalid and incompatible targets',()=>{
 for(const item of [{reps:8,repsMax:7},{reps:8,targetRirMin:3},{reps:8,targetRirMin:4,targetRirMax:3},{reps:8,targetDurationMaxSeconds:30},{reps:8,targetRirMin:0,targetRirMax:11}])
   assert.equal(targets.valid(item,false),false);
 assert.equal(targets.valid({targetDurationSeconds:20,targetDurationMaxSeconds:10},true),false);
 assert.equal(targets.valid({targetDurationSeconds:20,targetRirMin:3,targetRirMax:4},true),false);
});
test('copy and switch preserve compatible targets and clear incompatible units',()=>{
 const item={reps:8,repsMax:12,targetRirMin:3,targetRirMax:4};
 assert.deepEqual(targets.extensions(item),{repsMax:12,targetDurationMaxSeconds:null,targetRirMin:3,targetRirMax:4,countingMode:'TOTAL'});
 targets.switchUnit(item,false,false);
 assert.equal(item.repsMax,12);
 targets.switchUnit(item,false,true);
 assert.equal(item.targetDurationSeconds,45);
 assert.equal(item.reps,null);
 assert.equal(item.repsMax,null);
 assert.equal(item.targetRirMin,null);
 assert.equal(targets.valid(item,true),true);
});
test('editor load, duplicate, save, and session label paths include extension fields',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8');
 const html=fs.readFileSync(path.join(dir,'index.html'),'utf8');
 assert.equal((app.match(/\.\.\.FitCorePlanTargets\.extensions\(/g)||[]).length,4);
 assert.match(app,/data-plan-exercise-action="targets"/);
 assert.match(app,/plan-targets-form.*addEventListener\('submit'/);
 assert.match(app,/exercise\.plannedRirMin/);
 assert.ok(html.indexOf('plan-targets.js')<html.indexOf('src="./app.js"'));
 assert.match(html,/id="plan-targets-dialog"/);
});

test('explicit paired sides preserve counting mode and reject incompatible distances',()=>{
 const e={reps:10,countingMode:'PER_SIDE'};
 assert.equal(targets.extensions(e).countingMode,'PER_SIDE');
 assert.equal(targets.label(e,false,duration.format),'10 reps por lado');
 assert.equal(targets.multiplier(e),2);
 assert.equal(targets.valid({...e,targetDistanceMeters:20},false),false);
 assert.equal(targets.supportsPerSide({laterality:'ALTERNATING'}),true);
 targets.normalizeVariant(e,{laterality:'BILATERAL'});
 assert.equal(e.countingMode,'TOTAL');
});
