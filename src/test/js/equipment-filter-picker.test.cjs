'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const dir=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const icons=require(path.join(dir,'equipment-picker-icons.js'));
const app=fs.readFileSync(path.join(dir,'app.js'),'utf8');
const html=fs.readFileSync(path.join(dir,'index.html'),'utf8');
const css=fs.readFileSync(path.join(dir,'styles.css'),'utf8');

test('only the first three equipment codes are illustrated; placeholders are explicit',()=>{
 const expected=['BARBELL','DUMBBELL','EZ_BAR','CABLE','MACHINE_SELECTORISED',
 'MACHINE_PLATE_LOADED','SMITH_MACHINE','BODYWEIGHT','TRAP_BAR','KETTLEBELL',
 'WEIGHT_PLATE','BENCH','BAND','MEDICINE_BALL','AB_WHEEL','WRIST_ROLLER','NONE'];
 assert.deepEqual([...icons.EQUIPMENT],expected);
 assert.deepEqual(Object.keys(icons.IMAGES),['BARBELL','DUMBBELL','EZ_BAR']);
 for(const code of expected){
  const svg=icons.icon(code);
  assert.match(svg,/^<svg /);
  assert.match(svg,/aria-hidden="true"/);
  assert.match(svg,/viewBox="0 0 64 64"/);
  if(['BARBELL','DUMBBELL','EZ_BAR'].includes(code)){
   assert.match(svg,/ei-premium/);
   assert.match(svg,/preserveAspectRatio="xMidYMid meet"/);
  }else{
   assert.match(svg,/ei-placeholder/);
   assert.doesNotMatch(svg,/<image/);
  }
 }
 assert.match(icons.icon(''),/ei-placeholder/);
 assert.throws(()=>icons.icon('OTHER'),RangeError);
 assert.throws(()=>icons.icon('BARBELL',{className:'bad" onload="x"'}),TypeError);
});

test('each approved equipment illustration is a 360 square independent compressed WebP',()=>{
 for(const [code,slug] of [['BARBELL','barbell'],['DUMBBELL','dumbbell'],['EZ_BAR','ez-bar']]){
  const name='equipment-icon-'+slug+'.svg';
  assert.ok(icons.icon(code).includes('./'+name+'?v=1'));
  const svg=fs.readFileSync(path.join(dir,name),'utf8');
  assert.match(svg,/width="360" height="360" viewBox="0 0 360 360"/);
  const images=[...svg.matchAll(/href="data:image\/webp;base64,([A-Za-z0-9+/=]+)"/g)];
  assert.equal(images.length,1,code+' must only embed its own image');
  const bytes=Buffer.from(images[0][1],'base64');
  assert.ok(bytes.length<30000,code+' must not embed an atlas');
  assert.equal(bytes.toString('ascii',0,4),'RIFF');
  assert.equal(bytes.toString('ascii',8,12),'WEBP');
  assert.equal(bytes.toString('ascii',12,16),'VP8X');
  assert.equal(bytes.readUIntLE(24,3)+1,360);
  assert.equal(bytes.readUIntLE(27,3)+1,360);
  assert.ok((bytes[20]&0x10)!==0,'transparent outside the mint circle');
  assert.doesNotMatch(svg,/<clipPath|<mask|<image[^>]*href="https?:\/\//);
 }
});

test('equipment list stays synchronized with the original search filter',()=>{
 assert.match(html,/id="session-exercise-equipment" class="equipment-filter-native"/);
 assert.match(html,/id="session-equipment-filter-button"/);
 assert.match(html,/id="session-equipment-filter-list"[\s\S]*?role="listbox"/);
 assert.match(html,/equipment-picker-icons\.js" defer/);
 assert.ok(html.indexOf('equipment-picker-icons.js')<html.indexOf('app.js'));
 assert.match(app,/function initializeEquipmentFilter\(\)/);
 assert.match(app,/initializeEquipmentFilter\(\);/);
 assert.match(app,/native\.value=code/);
 assert.match(app,/native\.dispatchEvent\(new Event\('change',\{bubbles:true\}\)\)/);
 assert.match(app,/equipment: \$\('session-exercise-equipment'\)\?\.value \|\| ''/);
 assert.match(app,/event\.key==='ArrowDown'/);
 assert.match(app,/event\.key==='Escape'/);
 assert.match(app,/event\.key==='Tab'/);
 assert.match(css,/\.equipment-filter-option\[aria-selected="true"\]/);
 assert.match(css,/\.equipment-filter-menu\[hidden\]/);
 assert.match(css,/\.equipment-filter-option-icon:has\(\.ei-premium\)/);
});
