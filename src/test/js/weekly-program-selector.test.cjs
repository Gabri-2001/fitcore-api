const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const dir=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const W=require(path.join(dir,'weekly-program-selector.js'));
const program=(version,active=[1,4])=>({code:'full-body',version,name:'Cuerpo completo',description:'Fuerza y condición',goals:['GENERAL_STRENGTH'],experienceLevel:'BEGINNER',days:Array.from({length:7},(_,i)=>({dayIndex:i+1,rest:!active.includes(i+1)}))});
test('filters exact versions, relative availability, objective and accents',()=>{
 const items=[program(1),program(2),program(3,[1,3,5])];
 assert.deepEqual(W.filter(items,{query:'CONDICION',goal:'GENERAL_STRENGTH',days:[1,4]}).map(p=>p.version),[1,2]);
 assert.deepEqual(W.filter(items,{version:'2'}).map(p=>p.version),[2]);
 assert.equal(W.filter(items,{days:[]}).length,0);
 assert.equal(W.filter(items,{level:'ADVANCED'}).length,0);
});
test('aggregates requirements across selected weekly definitions',()=>{
 const step={options:[{required:['WALL','FLOOR_SPACE']},{required:['DUMBBELLS']}]};
 assert.deepEqual(W.requirements({days:[{definition:{steps:[step]}},{definition:{steps:[step,{cardio:{required:['SAFE_WALKING_SURFACE']}}]}}]}),['DUMBBELLS','FLOOR_SPACE','SAFE_WALKING_SURFACE','WALL']);
});
test('preview payload preserves independent repeated day choices and explicit empty inventory',()=>{
 assert.deepEqual(W.payload([],new Map([['4:2',3],['1:2',1]]),[4,1],new Map([[4,35],[1,20]]),90,'BEGINNER'),{
 inventory:[],preferences:[{dayIndex:1,stepOrder:2,optionOrder:1},{dayIndex:4,stepOrder:2,optionOrder:3}],availableDays:[1,4],sessionBudgets:[{dayIndex:1,maxMinutes:20},{dayIndex:4,maxMinutes:35}],maxWeeklyMinutes:90,experienceLevel:'BEGINNER'});
});
test('uses server individual muscle values, does not synthesize regional muscle rows',()=>{
 assert.deepEqual(W.mapRows({muscles:[{code:'a',primarySets:2,secondarySets:4,estimatedWeightedSets:4},{code:'b',estimatedWeightedSets:0}],muscleGroups:[{code:'CHEST',estimatedWeightedSets:8}]}),[{code:'a',primarySets:2,secondarySets:4,estimatedSets:4,role:'PRIMARY'}]);
});
test('rejects stale requests, other account, closed dialog and mismatched versions',()=>{
 const snap={epoch:2,owner:1},now={epoch:2,owner:1,authOwner:1,open:true};
 assert.equal(W.isCurrent(snap,now),true);
 for(const change of [{epoch:3},{authOwner:2},{open:false}])assert.equal(W.isCurrent(snap,{...now,...change}),false);
 const d={program:program(1)},r={program:program(1),previewOnly:true,canSave:false};
 assert.equal(W.matchesPreview(d,r),true);
 assert.equal(W.matchesPreview(d,{...r,program:program(2)}),false);
 assert.equal(W.matchesPreview(d,{...r,canSave:true}),false);
});
test('entry point and scripts are wired with separate confirmed import',()=>{
 const html=fs.readFileSync(path.join(dir,'index.html'),'utf8'),app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),source=fs.readFileSync(path.join(dir,'weekly-program-selector.js'),'utf8');
 assert.match(html,/id="plan-week-programs"/);assert.match(html,/id="weekly-program-dialog"/);
 assert.ok(html.indexOf('weekly-program-selector.js')<html.indexOf('src="./app.js"'));
 assert.match(app,/bindWeeklyProgramSelector\(\)/);
 assert.match(source,/makePlanMuscleSvg\(\{data\},'week'\)/);
 assert.doesNotMatch(source,/addPlanDay\(|savePlan\(|state\.planDays\s*=/);
});

test('weekly positions remain independent of display order and reject rest or duplicate positions',()=>{
 const day=(weekPosition)=>({weekPosition,dayType:'FULL_BODY',exercises:[{}],cardioBlocks:[]});
 assert.deepEqual(W.freePositions([day(5),day(1)]),[2,3,4,6,7]);
 assert.equal(W.validSchedule([day(5),day(1)]),true);
 assert.equal(W.validSchedule([day(1),day(1)]),false);
 assert.equal(W.validSchedule([{...day(1),dayType:'REST'}]),false);
 assert.equal(W.validSchedule([{...day(1),exercises:[]}]),false);
});
test('pins every resolved exercise separately, skips cardio and refuses partial results',()=>{
 const r={technicalReady:true,analysis:{weekly:{selectionComplete:true}},selections:[1,4].map(d=>({dayIndex:d,readyForGeneration:true,resolution:{steps:[{order:1,selected:{optionOrder:d===1?1:3}},{order:2,cardio:{}}]}}))};
 assert.deepEqual(W.pinnedChoices(r),[{dayIndex:1,stepOrder:1,optionOrder:1},{dayIndex:4,stepOrder:1,optionOrder:3}]);
 assert.throws(()=>W.pinnedChoices({...r,technicalReady:false}));
});
test('confirmation requires separate acknowledgement and pins the expected active id',()=>{
 const d={name:'test'},p={confirmationFingerprint:'abc',activePlan:{id:5},warningsRequireAcknowledgement:true,internalCandidate:true};
 assert.throws(()=>W.confirmationPayload(d,p,{activation:true,warnings:true}));
 assert.deepEqual(W.confirmationPayload(d,p,{activation:true,warnings:true,internal:true}),{draft:d,confirmationFingerprint:'abc',expectedActivePlanId:5,confirmActivation:true,acknowledgeWarnings:true,acknowledgeInternalCandidate:true});
});
test('weekly editor uses explicit revision route and the two-step import',()=>{
 const app=fs.readFileSync(path.join(dir,'app.js'),'utf8'),source=fs.readFileSync(path.join(dir,'weekly-program-selector.js'),'utf8');
 assert.match(app,/weekly-revision/);assert.match(app,/weekPosition:day.weekPosition/);
 assert.match(source,/prepare-import/);assert.match(source,/confirm-import/);
 assert.match(source,/planEditorSnapshot/);
});
