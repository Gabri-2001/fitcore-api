const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const app=fs.readFileSync(path.resolve(__dirname,'../../main/resources/static/fitcore-lab/app.js'),'utf8');
test('legacy plan editor cannot save or flatten a circuit plan',()=>{
 assert.match(app,/function planHasSavedCircuits\(\)/);
 assert.match(app,/if\(planHasSavedCircuits\(\)\)return toast/);
 assert.match(app,/\$\('plan-save'\)\.disabled=readOnly/);
 assert.match(app,/Plan con circuitos · Solo lectura/);
});
test('circuit day execution stays disabled while ordinary cardio remains supported',()=>{
 assert.match(app,/if\(fromPlan&&linkedDay\.circuits\?\.length\)return toast/);
 assert.match(app,/!day\?\.circuits\?\.length/);
 assert.match(app,/supportsSessionCardio:true/);
});
