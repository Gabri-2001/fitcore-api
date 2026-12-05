'use strict';
const test=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const dir=path.resolve(__dirname,'../../main/resources/static/fitcore-lab');
const icons=require(path.join(dir,'equipment-picker-icons.js'));
const muscleIcons=require(path.join(dir,'muscle-picker-icons.js'));
const app=fs.readFileSync(path.join(dir,'app.js'),'utf8');
const html=fs.readFileSync(path.join(dir,'index.html'),'utf8');
const css=fs.readFileSync(path.join(dir,'styles.css'),'utf8');

test('all seventeen equipment codes have premium illustrations without placeholders',()=>{
 const expected=['BARBELL','DUMBBELL','EZ_BAR','CABLE','MACHINE_SELECTORISED',
 'MACHINE_PLATE_LOADED','SMITH_MACHINE','BODYWEIGHT','TRAP_BAR','KETTLEBELL',
 'WEIGHT_PLATE','BENCH','BAND','MEDICINE_BALL','AB_WHEEL','WRIST_ROLLER','NONE'];
 assert.deepEqual([...icons.EQUIPMENT],expected);
 assert.deepEqual(Object.keys(icons.IMAGES),expected);
 assert.equal(new Set(Object.values(icons.IMAGES)).size,expected.length);
 for(const code of expected){
  const svg=icons.icon(code);
  assert.match(svg,/^<svg /);
  assert.match(svg,/aria-hidden="true"/);
  assert.match(svg,/viewBox="0 0 64 64"/);
  assert.match(svg,/ei-premium/);
  assert.match(svg,/preserveAspectRatio="xMidYMid meet"/);
  assert.doesNotMatch(svg,/ei-placeholder/);
 }
 assert.match(icons.icon(''),/ei-premium/);
 assert.notEqual(icons.icon('NONE'),icons.icon('BODYWEIGHT'));
 assert.notEqual(icons.icon('NONE'),icons.icon(''));
 assert.throws(()=>icons.icon('OTHER'),RangeError);
 assert.throws(()=>icons.icon('constructor'),RangeError);
 assert.throws(()=>icons.icon('BARBELL',{className:'bad" onload="x"'}),TypeError);
});

test('each approved equipment illustration is a 360 square independent compressed WebP',()=>{
 for(const [code,slug] of [
  ['BARBELL','barbell'],['DUMBBELL','dumbbell'],['EZ_BAR','ez-bar'],
  ['CABLE','cable'],['MACHINE_SELECTORISED','machine-selectorised'],
  ['MACHINE_PLATE_LOADED','machine-plate-loaded'],
  ['SMITH_MACHINE','smith-machine'],['BODYWEIGHT','bodyweight'],['TRAP_BAR','trap-bar'],
  ['KETTLEBELL','kettlebell'],['WEIGHT_PLATE','weight-plate'],['BENCH','bench'],
  ['BAND','band'],['MEDICINE_BALL','medicine-ball'],['AB_WHEEL','ab-wheel'],
  ['WRIST_ROLLER','wrist-roller'],['NONE','none']
 ]){
  const name='equipment-icon-'+slug+'.svg';
  const revision=code==='NONE'?'3':'2';
  assert.ok(icons.icon(code).includes('./'+name+'?v='+revision));
  const svg=fs.readFileSync(path.join(dir,name),'utf8');
  assert.match(svg,/width="360" height="360" viewBox="0 0 360 360"/);
  assert.match(svg,/FitCore shared mint palette/);
  const images=[...svg.matchAll(/href="data:image\/webp;base64,([A-Za-z0-9+/=]+)"/g)];
  assert.equal(images.length,1,code+' must only embed its own image');
  const bytes=Buffer.from(images[0][1],'base64');
  assert.ok(bytes.length<35000,code+' must not embed an atlas');
  assert.equal(bytes.toString('ascii',0,4),'RIFF');
  assert.equal(bytes.toString('ascii',8,12),'WEBP');
  assert.equal(bytes.toString('ascii',12,16),'VP8X');
  assert.equal(bytes.readUIntLE(24,3)+1,360);
  assert.equal(bytes.readUIntLE(27,3)+1,360);
  assert.ok((bytes[20]&0x10)!==0,'transparent outside the mint circle');
  assert.doesNotMatch(svg,/<clipPath|<mask|<image[^>]*href="https?:\/\//);
 }
});

test('all equipment reuses the all-muscles original asset, without copying it',()=>{
 const extractUrl=svg=>{
  const match=svg.match(/<image href="([^"]+)"/);
  assert.ok(match,'icon must reference an illustration');
  return match[1];
 };
 const equipmentUrl=extractUrl(icons.icon(''));
 const muscleUrl=extractUrl(muscleIcons.icon(''));
 assert.equal(equipmentUrl,muscleUrl);
 assert.equal(icons.ALL_EQUIPMENT_ICON,muscleUrl);
 assert.equal(equipmentUrl,'./muscle-icon-all.svg?v=2');
 assert.equal(fs.existsSync(path.join(dir,'equipment-icon-all.svg')),false,'no duplicate file is needed');
 assert.equal(fs.existsSync(path.join(dir,'muscle-icon-all.svg')),true);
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
