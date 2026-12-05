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
test('pure cardio classifies CARDIO and complementary cardio preserves exercise classification',()=>{
 const empty=classifier.classify([]);
 const pure=cardio.classification(empty,{exercises:[],cardioBlocks:[block()]});
 assert.equal(pure.structure,'CARDIO');assert.equal(pure.provisional,false);assert.equal(pure.knownSets,0);
 const base=classifier.classify([{sets:4,group:'CHEST',pattern:'HORIZONTAL_PUSH',code:'press',activations:[]},{sets:3,group:'TRICEPS',pattern:'ELBOW_EXTENSION',code:'tri',activations:[]}]);
 const day={exercises:[exercise()],cardioBlocks:[block()]};
 const mixed=cardio.classification(base,day);
 assert.deepEqual(mixed,base);
 assert.deepEqual(cardio.classification(base,{...day,cardioBlocks:[{...block(),modality:'RUN',durationMinSeconds:3600,durationMaxSeconds:3600}]}),base);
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
 for(const method of ['ordered','serialize','append','remove','moveSection','reorderSection','copyBlocks','classification','durationLabel'])assert.ok(app.includes('FitCorePlanCardio.'+method+'('));
 assert.match(app,/data-plan-step/);assert.match(app,/linkedDay\.cardioBlocks\?\.length/);
 assert.deepEqual(cardio.serialize({exercises:[]},e=>e),{exercises:[],cardioBlocks:[]});
});

test('cardio wheel preserves exact values and never offers zero or a maximum below minimum',()=>{
 const values=cardio.durationOptions(617);
 assert.ok(values.includes(617));assert.ok(values.includes(600));assert.ok(values.includes(900));
 assert.ok(!values.includes(0));assert.ok(values.includes(5));assert.ok(values.includes(135));
 assert.ok(values.every((v,i)=>i===0||v>values[i-1]));
 const max=cardio.durationOptions(600,617);
 assert.equal(max[0],617);assert.ok(max.every(v=>v>=617));assert.ok(max.includes(660));
 assert.deepEqual(cardio.durationOptions(359999,359999),[359999]);
});
test('cardio uses cards with labelled metrics and compact modal shares duration wheel',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),html=fs.readFileSync(path.join(dir,'index.html'),'utf8'),css=fs.readFileSync(path.join(dir,'styles.css'),'utf8');
 const row=app.slice(app.indexOf('function cardioEditor('),app.indexOf('function updatePlanCardioDurationMode'));
 assert.match(row,/plan-order-controls/);assert.match(row,/plan-cardio-distance-cell/);assert.match(row,/plan-cardio-intensity/);assert.doesNotMatch(row,/plan-cardio-na/);
 assert.doesNotMatch(row,/plan-cardio-tag/);assert.match(row,/data-plan-row-menu-toggle/);
 assert.match(row,/plan-cardio-chips/);
 assert.match(row,/FitCorePlanCardio\.durationLabel/);
 assert.match(css,/#view-plans \.plan-cardio-rows\s*\{[^}]*gap:9px/);
 assert.doesNotMatch(app,/plan-cardio-columns/);
 assert.doesNotMatch(app,/plan-cardio-position|Orden de sesión:/);
 assert.doesNotMatch(html,/id="plan-cardio-position"/);
 assert.match(css,/#plan-cardio-dialog\[open\]\s*\{[^}]*height:550px;[^}]*overflow:hidden/);
 assert.match(html,/id="plan-cardio-distance-enabled"/);
 assert.match(app,/data-plan-section="cardio"/);
 assert.match(html,/id="plan-cardio-duration-mode"/);
 assert.match(html,/data-cardio-duration-wheel="min"/);assert.match(html,/data-cardio-duration-wheel="max"/);
 assert.match(app,/mode:'plan-cardio',seconds,input/);
 assert.match(app,/FitCorePlanCardio\.durationOptions\(seconds,minimum\)/);
 assert.match(app,/context\?\.mode==='plan-cardio'/);
 assert.match(app,/plan-cardio-duration-mode'\)\.value==='range'/);
});

test('separate section ordering preserves cross-kind execution positions',()=>{
 const day={exercises:[exercise('a'),exercise('b'),exercise('c')],cardioBlocks:[block('WARM_UP',1),block('MAIN',3)]};
 const order=()=>cardio.ordered(day).map(s=>s.kind==='exercise'?s.value.exerciseVariantCode:s.value.phase);
 assert.equal(cardio.reorderSection(day,'exercise',[2,0,1]),true);
 assert.deepEqual(order(),['WARM_UP','c','MAIN','a','b']);
 assert.equal(cardio.moveSection(day,'cardio',0,1),true);
 assert.deepEqual(order(),['MAIN','c','WARM_UP','a','b']);
 assert.equal(cardio.placeCardio(day,day.cardioBlocks[0],5),true);
 assert.deepEqual(order(),['c','WARM_UP','a','b','MAIN']);
 assert.equal(cardio.reorderSection(day,'exercise',[0,0,1]),false);
 assert.deepEqual(cardio.serialize(day,e=>({...e})).cardioBlocks.map(b=>b.blockOrder),[2,5]);
});
test('distance units round-trip without silent rounding or default 0.01 m',()=>{
 assert.equal(cardio.distanceToMeters('5','km'),5000);
 assert.equal(cardio.distanceToMeters('0.00001','km'),0.01);
 assert.equal(cardio.distanceToMeters('0.000001','km'),null);
 assert.equal(cardio.distanceToMeters('','m'),null);
 assert.equal(cardio.distanceToMeters('0','m'),null);
 assert.equal(cardio.distanceToMeters('12.345','m'),null);
 assert.equal(cardio.distanceFromMeters(1250.25,'km'),1.25025);
 assert.equal(cardio.distanceToMeters(cardio.distanceFromMeters(1250.25,'km'),'km'),1250.25);
 assert.equal(cardio.distanceLabel(5000),'5 km');
 assert.equal(cardio.distanceLabel(500),'500 m');
 assert.equal(cardio.distanceLabel(null),'Sin objetivo');
});

test('adaptive sections start with exercises except explicitly selected cardio days',()=>{
 assert.deepEqual(cardio.sectionsForDay({dayType:'PUSH',dayTypeManual:true,exercises:[],cardioBlocks:[]}),{exercise:true,cardio:false,cardioOnly:false});
 assert.deepEqual(cardio.sectionsForDay({dayType:'FULL_BODY',dayTypeManual:false,exercises:[],cardioBlocks:[]}),{exercise:true,cardio:false,cardioOnly:false});
 assert.deepEqual(cardio.sectionsForDay({dayType:'CARDIO',dayTypeManual:true,exercises:[],cardioBlocks:[]}),{exercise:false,cardio:true,cardioOnly:true});
 assert.deepEqual(cardio.sectionsForDay({dayType:'CARDIO',dayTypeManual:false,exercises:[],cardioBlocks:[]}),{exercise:true,cardio:false,cardioOnly:false});
});
test('sections follow actual additions/removals, retain saved activities and are isolated per day',()=>{
 const push={dayType:'PUSH',dayTypeManual:true,exercises:[exercise()],cardioBlocks:[]};
 const running={dayType:'CARDIO',dayTypeManual:true,exercises:[],cardioBlocks:[]};
 assert.equal(cardio.sectionsForDay(push).cardio,false);
 cardio.append(push,'cardio',block());
 assert.deepEqual(cardio.sectionsForDay(push),{exercise:true,cardio:true,cardioOnly:false});
 assert.equal(cardio.sectionsForDay(running).exercise,false);
 cardio.append(running,'exercise',exercise());
 assert.deepEqual(cardio.sectionsForDay(running),{exercise:true,cardio:true,cardioOnly:false});
 cardio.remove(running,'exercise',0);
 assert.equal(cardio.sectionsForDay(running).exercise,false);
 cardio.remove(push,'cardio',0);
 assert.equal(cardio.sectionsForDay(push).cardio,false);
 assert.equal(cardio.sectionsForDay(running).cardio,true);
 const automatic={dayType:'FULL_BODY',dayTypeManual:false,exercises:[],cardioBlocks:[block()]};
 assert.deepEqual(cardio.sectionsForDay(automatic),{exercise:false,cardio:true,cardioOnly:true});
 const saved={dayType:'CARDIO',dayTypeManual:true,exercises:[exercise()],cardioBlocks:[block()]};
 assert.deepEqual(cardio.sectionsForDay(saved),{exercise:true,cardio:true,cardioOnly:false});
});
test('header exposes both add actions in the requested order; sections and muscle summary are conditional',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),css=fs.readFileSync(path.join(dir,'styles.css'),'utf8');
 const renderer=app.slice(app.indexOf('function renderPlanDays()'),app.indexOf('let planDragState'));
 const header=renderer.slice(renderer.indexOf('<header class="plan-day-editor-head">'),renderer.indexOf('</header>'));
 assert.ok(header.includes('data-configure-plan-day')&&header.includes('data-add-plan-cardio')&&header.includes('data-add-plan-exercise'));
 assert.ok(header.indexOf('data-configure-plan-day')<header.indexOf('data-add-plan-cardio'));
 assert.ok(header.indexOf('data-add-plan-cardio')<header.indexOf('data-add-plan-exercise'));
 assert.equal((renderer.match(/data-add-plan-cardio/g)||[]).length,1);
 assert.match(renderer,/FitCorePlanCardio\.sectionsForDay\(day\)/);
 assert.ok(renderer.includes('${sections.exercise?`<div class="plan-exercise-table">'));
 assert.ok(renderer.includes('${sections.cardio?`<section class="plan-cardio-section'));
 assert.match(renderer,/if\(sections\.exercise\)void renderPlanMusclePreview\(\)/);
 assert.match(css,/\.plan-day-muscle-area\[hidden\]/);
 const add=app.slice(app.indexOf('function savePlanCardio('),app.indexOf('async function removePlanCardio('));
 assert.match(add,/FitCorePlanCardio\.append\(draft\.day,'cardio',saved\)/);
 assert.match(add,/renderPlanMode\(\)/);
});

test('compact duration labels preserve exact bounds and distinguish fixed times',()=>{
 const format=cardio.durationLabel;
 assert.equal(format(600,900),'10–15 min');
 assert.equal(format(600,600),'10 min');
 assert.equal(format(45,50),'45–50 s');
 assert.equal(format(45,60),'45 s – 1 min');
 assert.equal(format(617,915),'10 min 17 s – 15 min 15 s');
 assert.equal(format(3600,5400),'1 h – 1 h 30 min');
 assert.equal(format(3600,7200),'1–2 h');
 assert.equal(format(359999,359999),'99 h 59 min 59 s');
 assert.equal(format(0,600),'—');
 assert.equal(format(900,600),'—');
});
test('high intensity is a display label; stored enum and edited block order survive',()=>{
 assert.equal(cardio.INTENSITIES.VIGOROUS,'Alta');
 const initial={...block('MAIN',2),intensity:'VIGOROUS'};
 const day={exercises:[exercise('a'),exercise('b')],cardioBlocks:[initial]};
 assert.equal(cardio.valid(initial),true);
 Object.assign(initial,{durationMinSeconds:1200,durationMaxSeconds:1200});
 cardio.append(day,'cardio',block('COOL_DOWN'));
 const payload=cardio.serialize(day,e=>({...e}));
 assert.deepEqual(payload.cardioBlocks.map(b=>b.blockOrder),[2,4]);
 assert.equal(payload.cardioBlocks[0].intensity,'VIGOROUS');
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8');
 const save=app.slice(app.indexOf('function savePlanCardio('),app.indexOf('async function removePlanCardio('));
 assert.match(save,/FitCorePlanCardio\.append\(draft\.day,'cardio',saved\)/);
 assert.match(save,/Object\.assign\(saved,block\)/);
 assert.doesNotMatch(save,/placeCardio/);
});
