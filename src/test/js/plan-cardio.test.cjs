'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const dir=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const cardio=require(path.join(dir,'plan-cardio.js'));
const summary=require(path.join(dir,'plan-session-summary.js'));
const classifier=require(path.join(dir,'day-classifier.js'));
const block=(phase='MAIN',blockOrder=1)=>({blockOrder,modality:'WALK',phase,intensity:'MODERATE',durationMinSeconds:600,durationMaxSeconds:900,targetDistanceMeters:null,instructions:null});
const exercise=(code='press')=>({exerciseVariantCode:code,sets:2,reps:10,restSeconds:90});
test('mixed hydration, append, reorder, remove and serialization preserve shared order',()=>{
 const day={exercises:[exercise('a'),exercise('b')],cardioBlocks:[block('WARM_UP',1),block('MAIN',3)]};
 const order=()=>cardio.ordered(day).map(s=>s.kind==='exercise'?s.value.exerciseVariantCode:s.value.phase);
 assert.deepEqual(order(),['WARM_UP','a','MAIN','b']);
 cardio.append(day,'exercise',exercise('c'));
 assert.deepEqual(order(),['WARM_UP','a','MAIN','b','c']);
 assert.equal(cardio.move(day,'exercise',0,-1),true);
 assert.deepEqual(order(),['a','WARM_UP','MAIN','b','c']);
 assert.equal(cardio.reorder(day,[4,1,2,3,0]),true);
 assert.deepEqual(order(),['c','WARM_UP','MAIN','b','a']);
 cardio.remove(day,'cardio',0);
 cardio.remove(day,'exercise',1);
 const payload=cardio.serialize(day,e=>({...e}));
 assert.deepEqual(payload.exercises.map(e=>[e.exerciseVariantCode,e.exerciseOrder]),[['c',1],['a',3]]);
 assert.equal(payload.cardioBlocks[0].blockOrder,2);
 assert.equal(cardio.reorder(day,[0,0,2]),false);
 assert.deepEqual(cardio.copyBlocks(day.cardioBlocks),day.cardioBlocks);
 const clone=cardio.copyBlocks(day.cardioBlocks);clone[0].durationMinSeconds=1;
 assert.equal(day.cardioBlocks[0].durationMinSeconds,600);
});
test('validates duration, distance and enum values',()=>{
 assert.equal(cardio.valid(block()),true);
 for(const patch of [{modality:'constructor'},{durationMinSeconds:0},{durationMaxSeconds:599},{targetDistanceMeters:0},{targetDistanceMeters:1.234},{instructions:'a'.repeat(1001)}])
    assert.equal(cardio.valid({...block(),...patch}),false);
 assert.equal(cardio.valid({...block(),targetDistanceMeters:1200.25}),true);
});
test('pure cardio and mixed classify without inflating strength; warm-up alone preserves structure',()=>{
 const empty=classifier.classify([]);
 const pure=cardio.classification(empty,{exercises:[],cardioBlocks:[block()]});
 assert.equal(pure.structure,'CARDIO');assert.equal(pure.provisional,false);assert.equal(pure.knownSets,0);
 const base=classifier.classify([{sets:4,group:'CHEST',pattern:'HORIZONTAL_PUSH',code:'press',activations:[]},{sets:3,group:'TRICEPS',pattern:'ELBOW_EXTENSION',code:'tri',activations:[]}]);
 const day={exercises:[exercise()],cardioBlocks:[block()]};
 const mixed=cardio.classification(base,day);
 assert.equal(mixed.structure,'MIXED');assert.deepEqual(mixed.directSets,base.directSets);
 assert.equal(mixed.provisional,false);
 assert.equal(cardio.classification(base,{...day,cardioBlocks:[block('WARM_UP')]}).structure,base.structure);
});
test('cardio only and mixed duration totals exclude cardio from exercise sets',()=>{
 const pure=summary.summarize([],undefined,{cardioBlocks:[block()]});
 assert.equal(pure.exerciseCount,0);assert.equal(pure.plannedSets,0);
 assert.equal(pure.lowerSeconds,600);assert.equal(pure.upperSeconds,900);
 assert.equal(pure.durationLabel,'≈ 10–15 min');
 const mixed=summary.summarize([exercise()],undefined,{cardioBlocks:[block()]});
 assert.equal(mixed.plannedSets,2);assert.equal(mixed.cardioCount,1);
 assert.equal(mixed.lowerSeconds,730);assert.equal(mixed.upperSeconds,1070);
});
test('editor lifecycle, shared drag, explicit empty arrays and session guard are wired',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),html=fs.readFileSync(path.join(dir,'index.html'),'utf8');
 assert.ok(html.indexOf('plan-cardio.js')<html.indexOf('src="./app.js"'));
 assert.match(html,/id="plan-cardio-dialog"/);
 for(const method of ['ordered','serialize','append','remove','move','reorder','copyBlocks','classification'])assert.ok(app.includes('FitCorePlanCardio.'+method+'('));
 assert.match(app,/data-plan-step/);assert.match(app,/linkedDay\.cardioBlocks\?\.length/);
 assert.deepEqual(cardio.serialize({exercises:[]},e=>e),{exercises:[],cardioBlocks:[]});
});
