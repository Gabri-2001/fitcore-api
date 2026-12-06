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
 assert.doesNotMatch(js,/state\.planDays\s*(?:=|\.push|\.splice)/);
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
