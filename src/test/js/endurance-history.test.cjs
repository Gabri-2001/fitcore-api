const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const h=require(path.join(root,'endurance-history.js'));
const rows=[
 {key:'session-cardio:1',source:'WORKOUT_SESSION',activityType:'BIKE',sessionDate:'2026-12-06',startedAt:null,elapsedSeconds:750,distanceMeters:null},
 {key:'activity:1',source:'MANUAL',activityType:'RUN',startedAt:'2026-12-05T12:00:00Z',elapsedSeconds:1800,distanceMeters:5000},
 {key:'activity:2',source:'MANUAL',activityType:'WALK',startedAt:'2026-12-06T12:00:00Z',elapsedSeconds:60,distanceMeters:0}
];
test('summaries count each source once and distinguish unknown and zero distance',()=>{
 assert.deepEqual(h.summary(rows),{count:3,elapsedSeconds:2610,distanceMeters:5000,distanceCount:2,sessionCount:1});
 assert.deepEqual(h.summary([rows[0]]),{count:1,elapsedSeconds:750,distanceMeters:0,distanceCount:0,sessionCount:1});
});
test('filters by local date and activity type, uses session date without inventing time',()=>{
 const now=new Date(2026,11,6,18);
 assert.equal(h.date(rows[0]),'2026-12-06');
 assert.equal(h.filter(rows,'BIKE','7',now).length,1);
 assert.equal(h.filter(rows,'all','1',now).length,2);
 assert.equal(h.filter(rows,'RUN','1',now).length,0);
});
test('daily total aggregates elapsed duration, trend displays last 14 active days',()=>{
 assert.deepEqual(h.daily(rows),[{date:'2026-12-05',elapsedSeconds:1800},{date:'2026-12-06',elapsedSeconds:810}]);
 assert.equal(h.durationLabel(3661),'1 h 1 min 1 s');
});
test('history API is used and blank manual measurements stay null',()=>{
 const app=fs.readFileSync(path.join(root,'app.js'),'utf8'),html=fs.readFileSync(path.join(root,'index.html'),'utf8');
 assert.match(app,/endurance-activities\/history/);
 assert.match(app,/distance=km==null\?null/);
 assert.match(app,/movingSeconds:moving,elapsedSeconds:elapsed/);
 assert.ok(html.indexOf('endurance-history.js')<html.indexOf('src="./app.js"'));
 assert.match(html,/id="endurance-km"[^>]*placeholder="Sin registrar"/);
});
