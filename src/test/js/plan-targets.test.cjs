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

test('range editing cannot cross bounds and RIR includes zero',()=>{
 assert.deepEqual(targets.bounds(12,8,1,2147483647),{low:12,high:12});
 assert.deepEqual(targets.bounds(4,2,0,10),{low:4,high:4});
 assert.deepEqual(targets.bounds(0,0,0,10),{low:0,high:0});
 assert.equal(targets.constrain(11,0,10),10);
 assert.equal(targets.constrain(-1,0,10),0);
 assert.equal(targets.constrain(1.5,1,10),null);
 assert.equal(targets.constrain(null,1,10),null);
 assert.equal(targets.constrain(30,60,359999),60);
});
test('table displays complete objectives, optional RIR and side indicator independently',()=>{
 assert.deepEqual(targets.display({reps:8,repsMax:12,targetRirMin:0,targetRirMax:2,countingMode:'PER_SIDE'},false,duration.format),{target:'8–12',range:true,rir:'0–2',perSide:true});
 assert.deepEqual(targets.display({reps:10},false,duration.format),{target:'10',range:false,rir:'—',perSide:false});
 assert.equal(targets.display({reps:10,targetRirMin:2,targetRirMax:2},false,duration.format).rir,'2');
 assert.equal(targets.display({targetDurationSeconds:20,targetDurationMaxSeconds:30},true,duration.format).target,'00:00:20–00:00:30');
});
test('full and compact targets use the same draft, range validation and existing time wheel',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),html=fs.readFileSync(path.join(dir,'index.html'),'utf8'),css=fs.readFileSync(path.join(dir,'styles.css'),'utf8');
 const row=app.slice(app.indexOf('function exerciseEditor('),app.indexOf('function cardioEditor('));
 assert.doesNotMatch(row,/plan-target-hint|targetLabel/);
 assert.match(row,/data-edit-plan-target="target"/);assert.match(row,/data-edit-plan-target="rir"/);
 assert.match(row,/data-exercise-durationSeconds/);assert.match(row,/data-exercise-reps/);
 assert.match(app,/<span>Reps \/ Tiempo<\/span><span>RIR<\/span>/);
 assert.match(app,/input\.min=String\(min\)/);
 assert.match(app,/updatePlanTargetControls\(true\)/);
 assert.match(app,/mode:'plan-targets',seconds:/);
 assert.match(app,/context\?\.mode==='plan-targets'/);
 assert.match(html,/id="plan-targets-rir-enabled"/);
 assert.match(html,/id="plan-targets-mode"/);
 assert.match(css,/#plan-targets-dialog\[open\].*height:560px/);
 assert.match(css,/#plan-targets-rir-enabled.*min-height:24px;max-height:24px/);
});

test('equal bounds serialize and render as fixed without clearing RIR',()=>{
 const fixed={reps:10,repsMax:10,targetRirMin:2,targetRirMax:2};
 assert.equal(targets.extensions(fixed).repsMax,null);
 assert.equal(targets.extensions(fixed).targetRirMax,2);
 assert.deepEqual(targets.display(fixed,false,duration.format),{target:'10',range:false,rir:'2',perSide:false});
 const timed={targetDurationSeconds:45,targetDurationMaxSeconds:45};
 assert.equal(targets.extensions(timed).targetDurationMaxSeconds,null);
 assert.equal(targets.display(timed,true,duration.format).range,false);
 assert.equal(targets.extensions({reps:8,repsMax:12}).repsMax,12);
 assert.equal(targets.valid({reps:10,repsMax:9},false),false);
 assert.equal(targets.valid({reps:10,repsMax:10,targetDurationSeconds:45},true),false);
});
test('fixed repetitions expose target editor alongside working stepper controls',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),css=fs.readFileSync(path.join(dir,'styles.css'),'utf8');
 const fixed=app.slice(app.indexOf('function planFixedRepsStepper('),app.indexOf('function exerciseEditor('));
 assert.match(fixed,/data-exercise-reps min="1"/);
 assert.match(fixed,/data-step-field="reps" data-step="-1"/);
 assert.match(fixed,/data-step-field="reps" data-step="1"/);
 assert.match(fixed,/data-edit-plan-target="target"/);
 assert.match(app,/planFixedRepsStepper\(exercise\.reps\|\|10\)/);
 assert.match(app,/high==null\|\|high===low\?'fixed':'range'/);
 assert.match(app,/Object\.assign\(exercise,proposed,FitCorePlanTargets\.extensions\(proposed\)\)/);
 assert.match(css,/\.target-modal-body \{[^}]*min-height:0;overflow:auto/);
 assert.match(css,/#plan-targets-form \{[^}]*grid-template-rows:auto minmax\(0,1fr\) auto auto/);
 assert.match(css,/#plan-targets-dialog\[data-quick="rir"\]\[open\] \{[^}]*height:600px/);
});
