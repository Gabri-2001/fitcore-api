const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const model=require(path.join(root,'session-circuits.js'));
const time='2026-12-06T12:00:00Z',now=Date.parse(time);
const a={round:1,station:1,status:'COMPLETED',resolvedAt:time,restAfterSeconds:30,sessionExerciseId:1,result:{setNumber:1,completed:true,reps:10}};
const b={round:1,station:2,status:'PENDING',sessionExerciseId:2,result:{setNumber:1,completed:false}};
const c={id:1,total:2,performed:1,skipped:0,resolved:false,next:b,stations:[{id:1},{id:2}],sequence:[a,b]};
test('recovers remaining rest from first resolution time, not page load',()=>{
 assert.equal(model.rest(c,now+12000).remaining,18);
 assert.equal(model.rest(c,now+30000),null);
 assert.equal(model.rest({...c,resolved:true},now),null);
});
test('round transition uses round rest; omissions and final station do not trigger rest',()=>{
 const next={...b,round:2,station:1};
 assert.equal(model.rest({...c,next,sequence:[{...a,restAfterSeconds:90},next]},now+1000).kind,'round');
 assert.equal(model.rest({...c,sequence:[{...a,status:'SKIPPED'},b]},now),null);
});
test('replaces canonical station sets without adding parallel rows',()=>{
 const map=new Map([[1,[{setNumber:1,completed:false}]],[3,[{setNumber:1,completed:true}]]]);
 model.mergeSets(map,c);model.mergeSets(map,c);
 assert.equal(map.size,3);assert.deepEqual(map.get(1),[a.result]);assert.deepEqual(map.get(2),[b.result]);
 assert.equal([...map.values()].flat().filter(s=>s.completed).length,2);
});
test('progress separates performed, skipped and pending; requires actual positive work',()=>{
 assert.deepEqual(model.counts({total:6,performed:2,skipped:1}),{performed:2,skipped:1,pending:3});
 assert.throws(()=>model.validate({reps:null},false));assert.throws(()=>model.validate({durationSeconds:0},true));
 assert.equal(model.validate({reps:10,rpe:8},false).reps,10);
});
test('loads circuit snapshots and hides legacy station rows, guards completion',()=>{
 const app=fs.readFileSync(path.join(root,'app.js'),'utf8'),html=fs.readFileSync(path.join(root,'index.html'),'utf8');
 assert.match(app,/supportsSessionCircuits:true/);
 assert.match(app,/supportsSessionCardio=true&supportsSessionCircuits=true/);
 assert.match(app,/api\(path\+'\/circuits'\)/);
 assert.match(app,/filter\(exercise=>exercise.circuitId==null\)/);
 assert.match(app,/state.sessionCircuits.some\(c=>!c.resolved\)/);
 assert.ok(html.indexOf('session-circuits.js')<html.indexOf('src="./app.js"'));
 assert.match(html,/id="session-circuit-dialog"/);
});
