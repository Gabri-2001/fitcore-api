const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const model=require(path.join(root,'template-selector.js'));
test('grouped filters and accent-insensitive search retain actual library items',()=>{
 const rows=[{name:'Tirón general',dayType:'PULL',code:'pull',description:'Espalda'},{name:'Cardio continuo',dayType:'CARDIO',code:'cardio',description:'Caminata'}];
 assert.deepEqual(model.filter(rows,'STRENGTH','TIRON'),[rows[0]]);
 assert.deepEqual(model.filter(rows,'ALL','caminata'),[rows[1]]);
 assert.deepEqual(model.filter(rows,'CARDIO','tirón'),[]);
});
test('fixed/ranged targets, per-side and duration display are distinct',()=>{
 assert.equal(model.target({min:15,max:20,unit:'SECONDS',countingMode:'PER_SIDE'}),'15–20 s / lado');
 assert.equal(model.target({min:10,max:10,unit:'REPETITIONS',countingMode:'TOTAL'}),'10 reps');
 assert.equal(model.duration(1200,1800),'20–30 min');
 assert.equal(model.duration(300,300),'5 min');
});
test('circuit group and anatomical work count stations once per round and exclude alternatives/cardio',()=>{
 const option=(code,sets)=>({variantCode:code,dose:{sets}});
 const steps=[{order:1,cardio:{}},{order:2,options:[option('a',1),option('alternative',1)]},{order:3,options:[option('b',1)]},{order:4,options:[option('c',2)]}];
 const detail={steps,circuits:[{firstOrder:2,lastOrder:3,rounds:3}]};
 const groups=model.groups(detail);
 assert.equal(groups.length,3);assert.deepEqual(groups[1].steps,steps.slice(1,3));
 assert.deepEqual(model.primaryWork(detail),[{code:'a',sets:3},{code:'b',sets:3},{code:'c',sets:2}]);
 assert.deepEqual(model.primaryWork({steps:[],circuits:[]}),[]);
});
test('selector loads actual API read-only, preserves manual entry and reuses anatomy helper',()=>{
 const app=fs.readFileSync(path.join(root,'app.js'),'utf8'),html=fs.readFileSync(path.join(root,'index.html'),'utf8'),js=fs.readFileSync(path.join(root,'template-selector.js'),'utf8');
 assert.match(app,/openTemplateSelector\(\)/);
 assert.match(app,/bindTemplateSelector\(\)/);
 assert.match(app,/return calculateExerciseMuscles\(exercises\)/);
 assert.match(js,/openPlanNewDayDialog\(\)/);
 assert.match(js,/await api\(templatePath\(owner\)/);
 assert.match(js,/templateCurrent\(epoch,owner\)/);
 assert.match(js,/calculateExerciseMuscles\(work\)/);
 assert.doesNotMatch(js,/method:\s*['"](?:PUT|DELETE|PATCH)['"]/);
 assert.equal((js.match(/method:\s*'POST'/g)||[]).length,1);
 assert.match(js,/\/preview'\s*,\{method:'POST'/);
 assert.doesNotMatch(js,/state\.planDays\.(?:push|splice)/);
 assert.match(js,/first\.initialPlaceholder/);
 assert.match(js,/addPlanDay\(day\)/);
 assert.ok(html.indexOf('template-selector.js')<html.indexOf('src="./app.js"'));
 assert.match(html,/id="template-selector-dialog"/);
});

test('equipment list is the union of actual options and cardio, not a presumed gym inventory',()=>{
 const detail={steps:[{options:[{required:['DUMBBELLS','FLAT_BENCH']},{required:['FLOOR_SPACE']}]},{cardio:{required:['SAFE_WALKING_SURFACE']}},{options:[{required:['DUMBBELLS']}]}]};
 assert.deepEqual(model.requiredCapabilities(detail),['DUMBBELLS','FLAT_BENCH','FLOOR_SPACE','SAFE_WALKING_SURFACE']);
 assert.deepEqual(model.requiredCapabilities({steps:[]}),[]);
 assert.deepEqual(model.previewPayload(new Set(['FLOOR_SPACE','DUMBBELLS']),new Map([[3,2],[1,3]])),{
 inventory:['DUMBBELLS','FLOOR_SPACE'],preferences:[{stepOrder:1,optionOrder:3},{stepOrder:3,optionOrder:2}]});
 assert.deepEqual(model.previewPayload(new Set(),new Map()),{inventory:[],preferences:[]});
});
test('adapted muscle summary uses only chosen slots and counts circuit rounds exactly once',()=>{
 const r={steps:[{order:1,selected:{variantCode:'alternative',dose:{sets:1}}},{order:2,selected:null},{order:3,cardio:{}},{order:4,selected:{variantCode:'other',dose:{sets:2}}}],circuits:[{firstOrder:1,lastOrder:2,rounds:3}]};
 assert.deepEqual(model.selectedWork(r),[{code:'alternative',sets:3},{code:'other',sets:2}]);
});

test('confirmed draft freezes exact selected alternatives and preserves mixed step order and cues',()=>{
 const detail={template:{code:'test',version:2,name:'Mixto',dayType:'MIXED'}};
 const selection={optionOrder:3,variantCode:'alternative',status:'AVAILABLE',dose:{sets:2,unit:'REPETITIONS',min:5,max:8,countingMode:'TOTAL',rirMin:3,rirMax:4,restSeconds:90},rationale:'Cue',requirementNotes:'Support'};
 const timed={optionOrder:1,variantCode:'timed',status:'AVAILABLE',dose:{sets:2,unit:'SECONDS',min:20,max:30,countingMode:'PER_SIDE',rirMin:null,rirMax:null,restSeconds:60}};
 const cardio={status:'AVAILABLE',modality:'WALK',phase:'WARM_UP',intensity:'EASY',minSeconds:300,maxSeconds:300,instructions:'Warm'};
 const preview={readyForGeneration:true,resolution:{code:'test',version:2,fullyAvailable:true,blockedOrders:[],steps:[{order:1,cardio},{order:2,selected:selection},{order:3,selected:timed}],circuits:[]}};
 const day=model.draftDay(detail,preview,new Set(['FLOOR_SPACE','SAFE_WALKING_SURFACE']));
 assert.deepEqual(day.templateImport.preferences,[{stepOrder:2,optionOrder:3},{stepOrder:3,optionOrder:1}]);
 assert.equal(day.exercises[0].reps,5);assert.equal(day.exercises[0].repsMax,8);
 assert.equal(day.exercises[0].executionInstructions,'Cue');assert.equal(day.exercises[0].requirementNotes,'Support');
 assert.equal(day.exercises[1].reps,null);assert.equal(day.exercises[1].targetDurationMaxSeconds,30);
 assert.equal(day.exercises[1].countingMode,'PER_SIDE');
 const cardioModel=require(path.join(root,'plan-cardio.js'));
 assert.deepEqual(cardioModel.serialize(day,e=>e).exercises.map(e=>e.exerciseOrder),[2,3]);
 day.exercises[0].reps=9;assert.equal(selection.dose.min,5);
 assert.throws(()=>model.draftDay(detail,{...preview,readyForGeneration:false},new Set()));
 assert.throws(()=>model.draftDay({template:{...detail.template,version:1}},preview,new Set()));
});
test('rest and circuit drafts preserve grouping and do not invent sets',()=>{
 const t={code:'rest',version:2,name:'Descanso',dayType:'REST'};
 const r={code:'rest',version:2,fullyAvailable:true,blockedOrders:[],steps:[],circuits:[]};
 const rest=model.draftDay({template:t},{readyForGeneration:true,resolution:r},new Set());
 assert.deepEqual(rest.exercises,[]);assert.deepEqual(rest.templateImport.preferences,[]);
 const dose={sets:1,unit:'REPETITIONS',min:8,max:10,countingMode:'TOTAL',restSeconds:0};
 const circuit={name:'A',firstOrder:1,lastOrder:2,rounds:2,transitionRestSeconds:60,roundRestSeconds:120,instructions:'Easy'};
 const day=model.draftDay({template:{...t,name:'Circuito',dayType:'CONDITIONING'}},
  {readyForGeneration:true,resolution:{...r,steps:[{order:1,selected:{optionOrder:1,variantCode:'a',status:'AVAILABLE',dose}},{order:2,selected:{optionOrder:1,variantCode:'b',status:'AVAILABLE',dose}}],circuits:[circuit]}},new Set());
 assert.equal(day.exercises.length,2);assert.equal(day.exercises[0].sets,1);
 assert.equal(day.circuits[0].rounds,2);assert.equal(day.circuits[0].lastExerciseOrder,2);
 const circuits=require(path.join(root,'plan-circuits.js'));
 assert.equal(circuits.valid(day),true);assert.equal(circuits.effective(day).reduce((a,e)=>a+e.sets,0),4);
});
test('plan payload records customization and requires explicit save confirmation',()=>{
 const app=fs.readFileSync(path.join(root,'app.js'),'utf8');
 assert.match(app,/customized:JSON\.stringify\(content\)!==day\.templateBaseline/);
 assert.match(app,/confirmAction\('Guardar plan con plantillas'/);
 assert.match(app,/templatePlanSaveBusy/);
});
