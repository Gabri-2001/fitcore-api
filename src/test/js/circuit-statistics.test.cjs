const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const app=fs.readFileSync(path.join(root,'app.js'),'utf8');
test('live volume counts completed station rounds once, preserving missing and zero load',()=>{
 const source=app.slice(app.indexOf('function calculateSessionVolume()'),app.indexOf('function renderSessionSummary()'));
 const state={sessionExercises:[{id:1,exerciseVariantCode:'external',countingMode:'PER_SIDE'},{id:2,exerciseVariantCode:'body'}],
 variants:[{code:'external',resistanceSource:'EXTERNAL_LOAD'},{code:'body',resistanceSource:'BODYWEIGHT'}],
 sessionSets:new Map([[1,[{completed:true,weight:20,reps:10},{completed:true,weight:null,reps:10},{completed:true,weight:0,reps:10},{completed:false,weight:200,reps:10}]],
 [2,[{completed:true,durationSeconds:30,loadMode:'BODYWEIGHT'}]]])};
 const result=vm.runInNewContext(source+'\ncalculateSessionVolume()',{
 state,FitCorePlanTargets:{multiplier:e=>e.countingMode==='PER_SIDE'?2:1}});
 assert.equal(result.volumeKg,400);assert.equal(result.completedSets,4);
 assert.equal(result.setsWithoutVolume,1);assert.equal(result.totalReps,60);
 assert.equal(result.totalTimedSeconds,30);
});
test('circuit compliance is displayed separately from global statistics',()=>{
 const html=fs.readFileSync(path.join(root,'index.html'),'utf8');
 assert.match(app,/c\.circuits/);assert.match(app,/circuit\?\.performedPercent/);
 assert.match(html,/id="stat-circuit-panel"/);
 assert.match(html,/ya están incluidas en las series y el volumen generales/);
});
