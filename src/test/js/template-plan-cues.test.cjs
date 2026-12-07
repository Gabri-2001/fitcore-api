const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const root=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const app=fs.readFileSync(path.join(root,'app.js'),'utf8');
test('editor preserves source day and exercise cues on loading, cloning and saving',()=>{
 assert.match(app,/sourceDayId:day\.id,sourceTemplateCode/);
 assert.match(app,/sourceDayId:day\.sourceDayId\?\?day\.id\?\?null,preservesTemplateMetadata:true/);
 assert.match(app,/executionInstructions:e\.executionInstructions\?\?null,requirementNotes:e\.requirementNotes\?\?null/);
 assert.match(app,/executionInstructions:exercise\.executionInstructions\?\?null,requirementNotes:exercise\.requirementNotes\?\?null/);
 assert.match(app,/exercise\.executionInstructions=null;exercise\.requirementNotes=null/);
});
test('planned cues are rendered separately from actual session notes and escaped',()=>{
 const source=app.slice(app.indexOf('function plannedCueMarkup('),app.indexOf('function exerciseEditor('));
 assert.match(source,/escapeHtml\(instructions\)/);
 assert.match(source,/escapeHtml\(requirements\)/);
 assert.match(app,/plannedCueMarkup\(exercise\.plannedExecutionInstructions,exercise\.plannedRequirementNotes\)/);
 const circuits=fs.readFileSync(path.join(root,'session-circuits.js'),'utf8');
 assert.match(circuits,/plannedCueMarkup\(circuitExercise\(c,current\)\.plannedExecutionInstructions/);
});
