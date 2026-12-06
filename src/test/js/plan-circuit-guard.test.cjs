const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const cardio=require(path.join(root,'plan-cardio.js'));
const circuits=require(path.join(root,'plan-circuits.js'));
const summary=require(path.join(root,'plan-session-summary.js'));
const exercise=name=>({exerciseVariantCode:name,sets:3,reps:10,restSeconds:90});
const draft=(first=2,last=3)=>({name:'A',firstExerciseOrder:first,lastExerciseOrder:last,rounds:3,transitionRestSeconds:30,roundRestSeconds:90,instructions:null});
const day=()=>({dayType:'MIXED',exercises:['a','b','c','d'].map(exercise),cardioBlocks:[],circuits:[]});
test('grouping preserves prescriptions and applies explicit station dose',()=>{
 const d=day();circuits.save(d,draft());
 assert.deepEqual(d.exercises.map(e=>e.sets),[3,1,1,3]);
 assert.deepEqual(d.exercises.map(e=>e.restSeconds),[90,0,0,90]);
 assert.deepEqual(circuits.effective(d).map(e=>e.sets),[3,3,3,3]);
 assert.equal(circuits.rest(d.circuits[0]),270);
 assert.equal(circuits.valid(d),true);
 assert.equal(cardio.serialize(d,e=>e).exercises[1].sets,1);
});
test('reorder inside circuit keeps grouping and crossing its boundary is refused',()=>{
 const d=day();circuits.save(d,draft());
 assert.equal(cardio.moveSection(d,'exercise',1,1),true);
 assert.deepEqual(d.exercises.map(e=>e.exerciseVariantCode),['a','c','b','d']);
 assert.equal(cardio.moveSection(d,'exercise',1,-1),false);
 assert.equal(cardio.remove(d,'exercise',1),false);
 assert.equal(cardio.remove(d,'exercise',0),true);
 assert.equal(d.circuits[0].firstExerciseOrder,1);
 assert.equal(d.circuits[0].lastExerciseOrder,2);
});
test('rejects overlap and cardio inside; permits resizing and independent copies',()=>{
 const d=day();circuits.save(d,draft());
 assert.ok(circuits.validate(d,draft(1,2),-1,false));
 circuits.save(d,draft(2,4),0);
 assert.equal(d.circuits[0].lastExerciseOrder,4);
 const copy=circuits.copy(d.circuits);copy[0].rounds=5;assert.equal(d.circuits[0].rounds,3);
 d.cardioBlocks=[{blockOrder:3}];assert.ok(circuits.validate(d,draft(2,4),0,false));
});
test('circuit summary uses rounds and circuit recovery without adding station rests',()=>{
 const d={dayType:'MIXED',exercises:[exercise('a'),exercise('b')],cardioBlocks:[],circuits:[]};
 circuits.save(d,draft(1,2));
 const result=summary.summarize(d.exercises,()=> 'REPETITIONS',{stationCircuits:d.exercises.map((_,i)=>circuits.station(d,i)),circuitRest:circuits.rest(d.circuits[0])});
 assert.equal(result.plannedSets,6);assert.equal(result.lowerSeconds,390);assert.equal(result.upperSeconds,510);
 assert.equal(result.hasAssumedRest,false);
});
test('editor persists circuits, loads and copies them; circuit execution stays guarded',()=>{
 const app=fs.readFileSync(path.join(root,'app.js'),'utf8'),html=fs.readFileSync(path.join(root,'index.html'),'utf8');
 assert.match(app,/circuits:FitCorePlanCircuits.copy\(day.circuits\)/);
 assert.match(app,/renderCircuitExerciseRows\(day\)/);
 assert.match(app,/FitCorePlanCircuits.effective\(day\).map\(exercise/);
 assert.match(app,/if\(fromPlan&&linkedDay\.circuits\?\.length\)return toast/);
 assert.doesNotMatch(app,/Plan con circuitos · Solo lectura/);
 assert.ok(html.indexOf('plan-circuits.js')<html.indexOf('src="./app.js"'));
});
