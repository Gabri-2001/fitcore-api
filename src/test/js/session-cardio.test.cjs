const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const cardio=require(path.join(root,'session-cardio.js'));
const base={elapsed:'00:12:30',moving:'',distance:'',unit:'km',heart:'',intensity:'',notes:''};
test('duration-only result never prepopulates optional metrics',()=>{
 assert.deepEqual(cardio.payload(base),{actualStartedAt:null,actualElapsedSeconds:750,actualMovingSeconds:null,actualDistanceMeters:null,averageHeartRate:null,perceivedIntensity:null,notes:null});
});
test('preserves actual zero, precise distance and moving time',()=>{
 assert.equal(cardio.payload({...base,distance:'0'}).actualDistanceMeters,0);
 const result=cardio.payload({...base,distance:'4.20025',moving:'00:12:00',heart:'135',intensity:'MODERATE'});
 assert.equal(result.actualDistanceMeters,4200.25);assert.equal(result.actualMovingSeconds,720);assert.equal(result.averageHeartRate,135);
});
test('validates duration, distance and heart rate',()=>{
 for(const patch of [{elapsed:''},{elapsed:'00:00:00'},{elapsed:'00:60:00'},{moving:'00:13:00'},{moving:'00:00:00'},{distance:'-1'},{distance:'0.000001'},{heart:'261'}])assert.throws(()=>cardio.payload({...base,...patch}));
});
test('summary excludes pending and skipped and preserves unknown distance',()=>{
 const s=cardio.summary([{status:'PENDING',durationMinSeconds:600},{status:'SKIPPED'},{status:'COMPLETED',actualElapsedSeconds:750,actualDistanceMeters:null},{status:'COMPLETED',actualElapsedSeconds:120,actualDistanceMeters:0}]);
 assert.deepEqual(s,{total:4,completed:2,skipped:1,pending:1,seconds:870,knownDistanceMeters:0,distanceCount:1});
 assert.equal(cardio.nextOrder([{plannedExerciseOrder:2}],[{blockOrder:3}]),4);
});
test('integrates cardio-aware loading, recovery, result dialog and finishing guard',()=>{
 const app=fs.readFileSync(path.join(root,'app.js'),'utf8'),html=fs.readFileSync(path.join(root,'index.html'),'utf8');
 assert.match(app,/supportsSessionCardio:true/);assert.match(app,/import-planned-exercises\?supportsSessionCardio=true/);
 assert.match(app,/api\(path\+'\/cardio-blocks'\)/);assert.match(app,/FitCoreSessionCardio\.summary\(state\.sessionCardio\)\.pending/);
 assert.match(html,/id="session-cardio-result-dialog"/);assert.match(html,/id="session-cardio-section"/);
 assert.ok(html.indexOf('session-cardio.js')<html.indexOf('src="./app.js"'));
 assert.doesNotMatch(app,/El registro de cardio planificado aún no está disponible/);
});
