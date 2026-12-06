(function(root){
'use strict';
const normalize=s=>String(s??'').trim().toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'');
const key=(day,step)=>day+':'+step;
function filter(items,{query='',goal='',level='',days=null,version=''}={}){
 const q=normalize(query),available=days==null?null:new Set(days);
 return items.filter(p=>(!goal||p.goals.includes(goal))&&(!level||p.experienceLevel===level)&&(!version||p.version===Number(version))&&
  (!available||p.days.every(d=>d.rest||available.has(d.dayIndex)))&&normalize([p.name,p.code,p.description].join(' ')).includes(q));
}
function requirements(detail){return [...new Set(detail.days.flatMap(d=>d.definition.steps.flatMap(s=>s.cardio?s.cardio.required:s.options.flatMap(o=>o.required))))].sort();}
function payload(inventory,preferences,days,budgets,weekly,experience){
 const result={inventory:[...new Set(inventory)].sort(),preferences:[...preferences].map(([k,optionOrder])=>{
  const [dayIndex,stepOrder]=k.split(':').map(Number);return {dayIndex,stepOrder,optionOrder};
 }).sort((a,b)=>a.dayIndex-b.dayIndex||a.stepOrder-b.stepOrder),availableDays:[...new Set(days)].sort((a,b)=>a-b),
 sessionBudgets:[...budgets].map(([dayIndex,maxMinutes])=>({dayIndex,maxMinutes})).sort((a,b)=>a.dayIndex-b.dayIndex)};
 if(weekly!=null)result.maxWeeklyMinutes=weekly;if(experience)result.experienceLevel=experience;return result;
}
function mapRows(summary){return (summary?.muscles||[]).filter(m=>m.estimatedWeightedSets>0).map(m=>({code:m.code,estimatedSets:m.estimatedWeightedSets,primarySets:m.primarySets,secondarySets:m.secondarySets,role:m.primarySets>0?'PRIMARY':'SECONDARY'}));}
function matchesPreview(detail,result){return !!detail&&result?.program?.code===detail.program.code&&result.program.version===detail.program.version&&result.previewOnly===true&&result.canSave===false;}
function isCurrent(snapshot,current){return current.open&&snapshot.epoch===current.epoch&&snapshot.owner===current.owner&&snapshot.owner===current.authOwner;}
function freePositions(days){const used=new Set(days.map(d=>d.weekPosition));return [1,2,3,4,5,6,7].filter(p=>!used.has(p));}
function validSchedule(days){return days.length>0&&days.length<=7&&new Set(days.map(d=>d.weekPosition)).size===days.length&&days.every(d=>Number.isInteger(d.weekPosition)&&d.weekPosition>=1&&d.weekPosition<=7&&d.dayType!=='REST'&&(d.exercises.length||d.cardioBlocks.length));}
function positionLabel(anchor,pos){const day=new Date(anchor+'T12:00:00Z');day.setUTCDate(day.getUTCDate()+pos-1);return 'D'+pos+' · '+day.toLocaleDateString('es-ES',{weekday:'short',timeZone:'UTC'});}
function pinnedChoices(preview){
 if(!preview?.technicalReady||!preview.analysis.weekly.selectionComplete)throw Error('Evalúa y resuelve todas las sesiones antes de importar.');
 const choices=[];
 for(const d of preview.selections){
  if(!d.readyForGeneration||!d.resolution)throw Error('Sesión incompleta.');
  for(const step of d.resolution.steps){if(step.cardio)continue;if(!step.selected)throw Error('Falta una alternativa confirmada.');choices.push({dayIndex:d.dayIndex,stepOrder:step.order,optionOrder:step.selected.optionOrder});}
 }
 return choices.sort((a,b)=>a.dayIndex-b.dayIndex||a.stepOrder-b.stepOrder);
}
function confirmationPayload(draft,prepared,checks){if(!checks.activation||prepared.warningsRequireAcknowledgement&&!checks.warnings||prepared.internalCandidate&&!checks.internal)throw Error('Confirma la activación y las advertencias.');
 return {draft,confirmationFingerprint:prepared.confirmationFingerprint,expectedActivePlanId:prepared.activePlan?.id??null,confirmActivation:true,acknowledgeWarnings:!!checks.warnings,acknowledgeInternalCandidate:!!checks.internal};
}
const api=Object.freeze({filter,requirements,payload,mapRows,matchesPreview,isCurrent,key,freePositions,validSchedule,positionLabel,pinnedChoices,confirmationPayload});
if(typeof module==='object'&&module.exports)module.exports=api;else root.FitCoreWeeklySelector=api;
})(typeof globalThis!=='undefined'?globalThis:this);

const weeklyUI={epoch:0,owner:null,items:[],mode:'library',filters:{query:'',goal:'',level:'',version:'',days:null},detail:null,last:null,inventory:new Set(),preferences:new Map(),days:new Set([1,2,3,4,5,6,7]),budgets:new Map(),weekly:null,experience:'',preview:null,day:1,importBusy:false,prepared:null};
const weekGoals={GENERAL_STRENGTH:'Fuerza general',HYPERTROPHY:'Hipertrofia',GENERAL_FITNESS:'Condición física general',AEROBIC_ENDURANCE:'Resistencia aeróbica',MOBILITY:'Movilidad',CONDITIONING:'Acondicionamiento'};
const weekLevels={BEGINNER:'Principiante',INTERMEDIATE:'Intermedio',ADVANCED:'Avanzado'};
const weekTypes={FULL_BODY:'Cuerpo completo',UPPER:'Superior',LOWER:'Inferior',PUSH:'Empuje',PULL:'Tirón',LEGS:'Piernas',CORE:'Zona media',ARMS:'Brazos',CARDIO:'Cardio',MOBILITY:'Movilidad',CONDITIONING:'Circuito',MIXED:'Mixto',REST:'Descanso'};
const weekGroups={CHEST:'Pectoral',BACK:'Espalda',SHOULDERS:'Hombros',SCAPULAR:'Escápula',ROTATOR_CUFF:'Manguito rotador',BICEPS:'Bíceps',TRICEPS:'Tríceps',FOREARMS:'Antebrazos',QUADRICEPS:'Cuádriceps',HAMSTRINGS:'Isquiotibiales',GLUTES:'Glúteos',ADDUCTORS:'Aductores',CALVES:'Gemelos',CORE:'Zona media',NECK:'Cuello',FULL_BODY:'Cuerpo completo'};
const weekIssueLabels={EQUIPMENT_UNAVAILABLE:'Material no disponible',PREFERRED_OPTION_UNAVAILABLE:'Alternativa manual no disponible',DUPLICATE_SELECTED_VARIANT:'Ejercicio seleccionado más de una vez',DAY_UNAVAILABLE:'Día fuera de la disponibilidad',SESSION_ESTIMATED_MIN_EXCEEDS_BUDGET:'La sesión supera el tiempo mínimo disponible',SESSION_ESTIMATED_MAX_EXCEEDS_BUDGET:'La sesión podría superar el tiempo disponible',WEEK_ESTIMATED_MIN_EXCEEDS_BUDGET:'El mínimo semanal supera el tiempo disponible',WEEK_ESTIMATED_MAX_EXCEEDS_BUDGET:'El máximo semanal podría superar el tiempo disponible',EXPERIENCE_LEVEL_MISMATCH:'Nivel del programa superior al declarado',GROUP_ONLY_REGION:'Mapeo disponible solo a nivel de grupo',UNCERTAIN_EVIDENCE:'Evidencia anatómica pendiente de revisión',NO_USABLE_ACTIVATION:'Activación muscular no disponible',NO_PRIMARY_OR_SECONDARY:'No hay mapeo principal o secundario',UNKNOWN_MAPPING_VERSION:'Versión anatómica desconocida',NO_OBSERVED_PRIMARY_EXPOSURE:'Sin participación principal observada',ADJACENT_PRIMARY_EXPOSURE:'Revisar estímulos musculares consecutivos',LOWER_BODY_AND_CARDIO:'Revisar distribución de piernas y cardio'};
function weekDialog(){return $('weekly-program-dialog');}
function weekSnapshot(){return {epoch:weeklyUI.epoch,owner:weeklyUI.owner};}
function weekCurrent(s){return FitCoreWeeklySelector.isCurrent(s,{epoch:weeklyUI.epoch,owner:weeklyUI.owner,authOwner:state.auth?.userId,open:weekDialog().open});}
function weekPath(){return '/api/users/'+encodeURIComponent(weeklyUI.owner)+'/workout-week-templates';}
function weekVersionPath(p){return weekPath()+'/'+encodeURIComponent(p.code)+'/versions/'+encodeURIComponent(p.version);}
function weekHeading(title,sub){$('weekly-program-title').textContent=title;$('weekly-program-subtitle').textContent=sub;$('weekly-program-back').hidden=weeklyUI.mode==='library';}
function weekStatus(message,action){$('weekly-program-content').innerHTML='<div class="template-state" role="status">'+escapeHtml(message)+(action?'<p><button type="button" class="button button-secondary" data-week-action="'+action+'">Reintentar</button></p>':'')+'</div>';}
function weekOptions(values,selected,empty){return '<option value="">'+escapeHtml(empty)+'</option>'+Object.entries(values).map(([v,n])=>'<option value="'+escapeHtml(v)+'" '+(v===selected?'selected':'')+'>'+escapeHtml(n)+'</option>').join('');}
function weekCalendar(program,interactive=false){
 return '<div class="weekly-calendar" aria-label="Posiciones relativas de la semana">'+program.days.map(d=>{
 const label=weekTypes[d.dayType]||d.dayType;
 const inside='<small>Día '+d.dayIndex+'</small><span class="weekly-day-icon">'+planDayIcon(d.dayType)+'</span><span>'+escapeHtml(label)+'</span>';
 return interactive?'<button type="button" class="weekly-day '+(d.rest?'is-rest':'')+'" data-week-day="'+d.dayIndex+'" aria-pressed="'+(weeklyUI.day===d.dayIndex)+'">'+inside+'</button>':'<span class="weekly-day '+(d.rest?'is-rest':'')+'">'+inside+'</span>';
 }).join('')+'</div>';
}
async function openWeeklyPrograms(){
 if(weekDialog().open)return;
 Object.assign(weeklyUI,{epoch:weeklyUI.epoch+1,owner:state.auth?.userId,items:[],mode:'library',detail:null,last:null,preview:null,filters:{query:'',goal:'',level:'',version:'',days:null}});
 weekDialog().showModal();await loadWeeklyLibrary();
}
async function loadWeeklyLibrary(){
 weeklyUI.mode='library';weeklyUI.detail=null;weeklyUI.preview=null;weeklyUI.epoch++;
 const snap=weekSnapshot();weekHeading('Programas semanales','Explora programas de siete posiciones y compara sus versiones.');weekStatus('Cargando programas…');
 try{if(snap.owner==null)throw Error('Inicia sesión para consultar programas.');
 const items=await api(weekPath());if(!weekCurrent(snap))return;
 if(!Array.isArray(items))throw Error('Respuesta no válida.');
 weeklyUI.items=items;renderWeeklyLibrary();
 }catch(e){if(weekCurrent(snap))weekStatus(e.message||'No se pudo consultar la biblioteca.','library');}
}
function weekAvailability(selected,attr){
 return '<div class="weekly-availability">'+[1,2,3,4,5,6,7].map(d=>'<label><input type="checkbox" '+attr+' value="'+d+'" '+(selected.has(d)?'checked':'')+'>D'+d+'</label>').join('')+'</div>';
}
function renderWeeklyLibrary(){
 weeklyUI.mode='library';weekHeading('Programas semanales','Elige una versión concreta. Los días son relativos, no fechas del calendario.');
 const f=weeklyUI.filters;
 $('weekly-program-content').innerHTML='<div class="weekly-filters"><label>Buscar<input id="weekly-search" type="search" maxlength="120" value="'+escapeHtml(f.query)+'" placeholder="Ej. fuerza"></label><label>Objetivo<select id="weekly-goal">'+weekOptions(weekGoals,f.goal,'Todos')+'</select></label><label>Experiencia<select id="weekly-level">'+weekOptions(weekLevels,f.level,'Todos')+'</select></label><label>Versión<select id="weekly-version">'+weekOptions({'1':'Original','2':'Cobertura ampliada'},f.version,'Todas')+'</select></label></div><fieldset class="weekly-filter-days"><legend>Posiciones disponibles para entrenar</legend>'+weekAvailability(new Set(f.days??[1,2,3,4,5,6,7]),'data-week-filter-day')+'</fieldset><div id="weekly-cards" class="weekly-cards"></div><p id="weekly-count" role="status" class="template-library-count"></p><p class="template-review-note">Las versiones internas solo están disponibles con la previsualización local habilitada. La consulta y evaluación no guardan cambios. La importación requiere confirmación explícita.</p>';
 renderWeeklyCards();
}
function renderWeeklyCards(){
 const items=FitCoreWeeklySelector.filter(weeklyUI.items,weeklyUI.filters);
 $('weekly-cards').innerHTML=items.map(p=>'<button type="button" class="template-library-card weekly-card" data-week-code="'+escapeHtml(p.code)+'" data-week-version="'+p.version+'"><span class="weekly-card-header"><strong>'+escapeHtml(p.name)+'</strong><span class="template-level">v'+p.version+'</span></span><small>'+p.activeDays+' días activos · '+escapeHtml(weekLevels[p.experienceLevel]||p.experienceLevel)+'</small>'+weekCalendar(p)+'<small>'+escapeHtml(p.description||'')+'</small><span class="weekly-goals">'+p.goals.map(g=>escapeHtml(weekGoals[g]||g)).join(' · ')+'</span>'+(p.developmentPreview?'<small class="weekly-review">Previsualización interna · En revisión</small>':'')+'</button>').join('')||'<p class="template-state">'+(weeklyUI.items.length?'No hay programas que coincidan con los filtros.':'No hay programas publicados disponibles. Si estás desarrollando en local, comprueba la configuración de previsualización.')+'</p>';
 $('weekly-count').textContent=items.length+' de '+weeklyUI.items.length+' versiones';
}
async function loadWeeklyDetail(code,version){
 weeklyUI.mode='detail';weeklyUI.epoch++;weeklyUI.last={code,version};weeklyUI.detail=null;weeklyUI.preview=null;
 const snap=weekSnapshot();weekHeading('Detalle del programa','Cargando definición…');weekStatus('Cargando sesiones…');
 try{const detail=await api(weekVersionPath({code,version}));if(!weekCurrent(snap))return;
 if(detail?.program?.code!==code||detail.program.version!==version)throw Error('Versión inesperada.');
 Object.assign(weeklyUI,{detail,inventory:new Set(),preferences:new Map(),days:new Set(weeklyUI.filters.days??[1,2,3,4,5,6,7]),budgets:new Map(),weekly:null,experience:weeklyUI.filters.level,day:detail.program.days.find(d=>!d.rest)?.dayIndex??1});
 renderWeeklyDetail();
 }catch(e){if(weekCurrent(snap))weekStatus(e.message||'No se pudo consultar el programa.','detail');}
}
function weekComparison(p){
 const versions=weeklyUI.items.filter(x=>x.code===p.code).sort((a,b)=>a.version-b.version);
 if(versions.length<2)return '';
 return '<div class="weekly-compare"><strong>Comparar versiones disponibles</strong><div class="weekly-compare-grid">'+versions.map(v=>'<button type="button" class="button button-secondary" data-week-code="'+escapeHtml(v.code)+'" data-week-version="'+v.version+'" '+(v.version===p.version?'disabled':'')+'>v'+v.version+' · '+v.days.reduce((n,d)=>n+d.exerciseCount,0)+' posiciones de ejercicio'+(v.version===p.version?' · Actual':'')+'</button>').join('')+'</div><small>Repeticiones de sesiones incluidas. El volumen y la duración se calculan al evaluar cada versión.</small></div>';
}
function renderWeeklyDetail(){
 const d=weeklyUI.detail,p=d.program;weekHeading(p.name,(weekLevels[p.experienceLevel]||p.experienceLevel)+' · Versión '+p.version+' · '+p.activeDays+' días activos');
 const required=FitCoreWeeklySelector.requirements(d);
 const remaining=new Set(required),groups=templateCapabilityGroups.map(([name,labels])=>[name,Object.keys(labels).filter(k=>remaining.delete(k))]);
 if(remaining.size)groups.push(['Otros requisitos',[...remaining]]);
 const check=k=>'<label class="template-capability"><input type="checkbox" data-week-capability value="'+escapeHtml(k)+'" '+(weeklyUI.inventory.has(k)?'checked':'')+'><span>'+escapeHtml(templateCapabilityLabel(k))+'</span></label>';
 $('weekly-program-content').innerHTML='<p class="template-description">'+escapeHtml(p.description||'')+'</p>'+(p.developmentPreview?'<p class="weekly-review">Programa interno · Pendiente de revisión profesional deportiva.</p>':'')+weekComparison(p)+'<div id="weekly-calendar-stage">'+weekCalendar(p,true)+'</div><section id="weekly-day-detail" class="weekly-section"></section><section class="weekly-section"><h3>Tu disponibilidad y tiempo</h3>'+weekAvailability(weeklyUI.days,'data-week-available')+'<div class="weekly-filters"><label>Nivel declarado<select id="weekly-experience">'+weekOptions(weekLevels,weeklyUI.experience,'Sin indicar')+'</select></label><label>Máximo semanal (min)<input id="weekly-budget" type="number" min="1" max="10080" step="1" placeholder="Opcional" value="'+(weeklyUI.weekly??'')+'"></label></div><div class="weekly-budget-grid">'+p.days.filter(x=>!x.rest).map(x=>'<label>Día '+x.dayIndex+' (min)<input type="number" min="1" max="1440" step="1" data-week-budget="'+x.dayIndex+'" placeholder="Opcional" value="'+(weeklyUI.budgets.get(x.dayIndex)??'')+'"></label>').join('')+'</div></section><section class="weekly-section"><h3>Equipamiento disponible</h3><p class="template-description">Confirma únicamente el material que puedes utilizar. No se presupone disponibilidad.</p><div class="template-inventory-grid">'+groups.filter(g=>g[1].length).map(([name,keys])=>'<fieldset><legend>'+escapeHtml(name)+'</legend>'+keys.map(check).join('')+'</fieldset>').join('')+'</div><div class="template-adapt-actions"><span id="weekly-inventory-count"></span><button type="button" class="button button-primary" data-week-action="evaluate">Evaluar programa</button></div></section><div id="weekly-result" aria-live="polite"></div><p class="template-review-note">'+escapeHtml(d.eligibilityRationale||'')+' '+escapeHtml(d.instructions||'')+' La evaluación no modifica tu plan. La importación exige una confirmación aparte.</p>';
 renderWeeklyDay();invalidateWeekly();
}
function renderWeeklyDay(){
 const d=weeklyUI.detail.days.find(x=>x.dayIndex===weeklyUI.day);if(!d)return;
 $('weekly-calendar-stage').innerHTML=weekCalendar(weeklyUI.detail.program,true);
 const def=d.definition,groups=FitCoreTemplateSelector.groups(def);
 $('weekly-day-detail').innerHTML='<h3>Día '+d.dayIndex+' · '+escapeHtml(def.template.name)+'</h3>'+(groups.length?groups.map(g=>g.step?templateStepMarkup(g.step):'<section class="template-circuit"><header><strong>'+escapeHtml(g.circuit.name)+' · '+g.circuit.rounds+' rondas</strong></header><div class="template-dose"><span>'+g.circuit.transitionRestSeconds+' s entre estaciones</span><span>'+g.circuit.roundRestSeconds+' s entre rondas</span></div>'+plannedCueMarkup(g.circuit.instructions,null)+g.steps.map(s=>templateStepMarkup(s,true)).join('')+'</section>').join(''):'<p>Descanso · Sin actividad obligatoria.</p>');
}
function invalidateWeekly(){
 weeklyUI.epoch++;weeklyUI.preview=null;weeklyUI.prepared=null;
 const required=FitCoreWeeklySelector.requirements(weeklyUI.detail);
 $('weekly-inventory-count').textContent=required.filter(k=>weeklyUI.inventory.has(k)).length+' de '+required.length+' requisitos confirmados';
 $('weekly-result').innerHTML='<p class="template-state">Evalúa el programa para consultar duración, alternativas y análisis muscular.'+(weeklyUI.preferences.size?' Se conservan tus preferencias manuales.':'')+'</p>';
}
function weekReadBudgets(){
 const inputs=[...weekDialog().querySelectorAll('[data-week-budget],#weekly-budget')];
 if(inputs.some(el=>!el.checkValidity()||(el.value!==''&&!Number.isInteger(Number(el.value))))){inputs.find(el=>!el.checkValidity())?.reportValidity();throw Error('Introduce límites de tiempo enteros y válidos.');}
 weeklyUI.budgets=new Map(inputs.filter(el=>el.dataset.weekBudget&&el.value!=='').map(el=>[Number(el.dataset.weekBudget),Number(el.value)]));
 weeklyUI.weekly=$('weekly-budget').value===''?null:Number($('weekly-budget').value);
}
async function evaluateWeekly(){
 if(!weeklyUI.detail||weeklyUI.owner!==state.auth?.userId||!weekDialog().open)return;
 weeklyUI.epoch++;weeklyUI.preview=null;weeklyUI.prepared=null;const snap=weekSnapshot(),detail=weeklyUI.detail;
 try{weekReadBudgets();const body=FitCoreWeeklySelector.payload(weeklyUI.inventory,weeklyUI.preferences,weeklyUI.days,weeklyUI.budgets,weeklyUI.weekly,weeklyUI.experience);
 $('weekly-result').innerHTML='<p class="template-state" role="status">Evaluando programa…</p>';
 const result=await api(weekVersionPath(detail.program)+'/preview',{method:'POST',body:JSON.stringify(body)});
 if(!weekCurrent(snap)||weeklyUI.detail!==detail)return;
 if(!FitCoreWeeklySelector.matchesPreview(detail,result))throw Error('Previsualización no válida o versión diferente.');
 weeklyUI.preview=result;renderWeeklyResult(result);
 }catch(e){if(weekCurrent(snap))$('weekly-result').innerHTML='<p role="alert" class="template-state">'+escapeHtml(e.message||'No se pudo evaluar el programa')+'</p><button type="button" class="button button-secondary" data-week-action="evaluate">Reintentar</button>';}
}
function weekResolved(result){
 return result.selections.map(d=>{
 const original=weeklyUI.detail.days.find(x=>x.dayIndex===d.dayIndex).definition,r=d.resolution;
 if(!r)return '<details class="weekly-resolved"><summary>Día '+d.dayIndex+' · Sin resolución</summary></details>';
 if(!r.steps.length)return '';
 const timing=result.duration.days.find(x=>x.dayIndex===d.dayIndex)?.estimate;
 const label=timing?FitCoreTemplateSelector.duration(timing.seconds.min,timing.seconds.max):'Duración desconocida';
 return '<details class="weekly-resolved" '+(d.dayIndex===weeklyUI.day||!d.readyForGeneration?'open':'')+'><summary>Día '+d.dayIndex+' · '+escapeHtml(original.template.name)+' · '+escapeHtml(label)+(d.readyForGeneration?'':' · Bloqueado')+'</summary>'+r.steps.map(s=>{
 if(s.cardio){const c=s.cardio;return '<article class="template-option"><strong>'+escapeHtml(templateCardioNames[c.modality]||c.modality)+'</strong><small>'+escapeHtml(templatePhaseNames[c.phase]||c.phase)+' · '+escapeHtml(FitCoreTemplateSelector.duration(c.minSeconds,c.maxSeconds))+'</small>'+templateMissing(c.missing||[])+'</article>';}
 const step=original.steps.find(x=>x.order===s.order),k=FitCoreWeeklySelector.key(d.dayIndex,s.order),preferred=weeklyUI.preferences.get(k);
 const name=o=>step?.options.find(x=>x.optionOrder===o.optionOrder)?.variantName||o.variantCode;
 const station=r.circuits.some(c=>s.order>=c.firstOrder&&s.order<=c.lastOrder);
 return '<article class="template-option">'+(s.selected?templateOptionMarkup({...s.selected,variantName:name(s.selected)},station):'<strong class="template-missing">Sin alternativa compatible</strong>')+'<label class="template-option-select">Ejercicio '+s.order+'<select data-week-option="'+k+'"><option value="auto" '+(preferred==null?'selected':'')+'>Automática · primera compatible</option>'+s.options.map(o=>'<option value="'+o.optionOrder+'" '+(preferred===o.optionOrder?'selected':'')+' '+(o.status!=='AVAILABLE'&&preferred!==o.optionOrder?'disabled':'')+'>'+escapeHtml(name(o)+(o.status==='AVAILABLE'?'':' · No disponible'))+'</option>').join('')+'</select></label><details class="template-alternatives"><summary>Material y alternativas</summary>'+s.options.map(o=>'<div class="template-option"><strong>'+escapeHtml(name(o))+'</strong><small>'+escapeHtml(FitCoreTemplateSelector.target(o.dose))+'</small>'+templateMissing(o.missing||[])+'</div>').join('')+'</details></article>';
 }).join('')+'</details>';
 }).join('');
}
function renderWeeklyResult(r){
 const s=r.analysis.weekly,rec=r.analysis.recovery,duration=r.duration.includedSeconds;
 const groups=s.muscleGroups.map(g=>{const f=rec.muscleGroups.find(x=>x.code===g.code);return '<tr><th scope="row">'+escapeHtml(weekGroups[g.code]||g.code)+'</th><td>'+g.primarySets+'</td><td>'+g.secondarySets+'</td><td>'+g.estimatedWeightedSets.toLocaleString('es-ES')+'</td><td>'+ (f?.substantiveDays.length??0)+'</td></tr>';}).join('');
 const issues=r.issues.map(i=>'<li class="weekly-issue" data-severity="'+escapeHtml(i.severity)+'"><strong>'+escapeHtml(({ERROR:'Error',BLOCKER:'Bloqueo',WARNING:'Revisar'})[i.severity]||i.severity)+' · '+escapeHtml(weekIssueLabels[i.code]||i.code)+'</strong><small>'+escapeHtml([i.dayIndex!=null?'Día '+i.dayIndex:null,i.otherDayIndex!=null?'Día '+i.otherDayIndex:null,i.step!=null?'Paso '+i.step:null,i.muscleGroup?weekGroups[i.muscleGroup]||i.muscleGroup:null,i.crossesCycleBoundary?'Entre semanas':null].filter(Boolean).join(' · '))+'</small></li>').join('');
 $('weekly-result').innerHTML='<section class="weekly-section"><h3>'+ (r.technicalReady?'Compatible técnicamente':'Programa pendiente de resolver')+'</h3><p class="weekly-review">'+(r.program.developmentPreview?'Pendiente de revisión profesional. ':'')+'Evaluación de solo lectura · La importación requiere confirmación separada.</p><div class="weekly-metrics">'+[['Sesiones analizadas',r.analysis.includedActiveDays+'/'+r.analysis.scheduledActiveDays],['Fuerza',s.conventionalResistanceSets+' series'],['Circuitos',s.circuitStationSets+' series'],['Movilidad',s.mobilitySets+' series'],['Cardio',FitCoreTemplateSelector.duration(s.cardioSeconds.min,s.cardioSeconds.max)],['Tiempo '+(r.duration.complete?'semanal':'parcial'),FitCoreTemplateSelector.duration(duration.min,duration.max)]].map(([n,v])=>'<div><small>'+escapeHtml(n)+'</small><strong>'+escapeHtml(String(v))+'</strong></div>').join('')+'</div>'+(!s.selectionComplete?'<p class="weekly-review">Informe parcial: días excluidos '+escapeHtml(rec.excludedDays.join(', '))+'. No representa toda la semana.</p>':'')+'<p class="template-review-note">Estimación sin esperas de material ni calentamientos adicionales. No es una medición de recuperación.</p></section><section class="weekly-section"><h3>Ejercicios seleccionados</h3><button type="button" class="button button-secondary" data-week-action="reset">Restablecer alternativas automáticas</button>'+weekResolved(r)+'</section><section class="weekly-section"><h3>Análisis muscular semanal</h3><div class="weekly-analysis"><div><div id="weekly-anatomy" class="template-anatomy"></div><p class="template-review-note" id="weekly-anatomy-note"></p></div><div class="weekly-table-wrap"><table class="weekly-muscle-table"><thead><tr><th>Grupo</th><th>Principal</th><th>Indirecta</th><th>Pond.</th><th>Días</th></tr></thead><tbody>'+groups+'</tbody></table>'+(groups?'':'<p>Sin exposición muscular de fuerza contabilizada.</p>')+'</div></div><p class="template-review-note">Ponderación orientativa: principal + 0,5 × indirecta. El SVG muestra únicamente músculos individuales disponibles; el informe por grupos puede incluir datos regionales adicionales.</p></section><section class="weekly-section"><h3>Advertencias y bloqueos ('+r.issues.length+')</h3>'+(issues?'<ul class="weekly-issues">'+issues+'</ul>':'<p>No se han detectado incidencias con los criterios actuales.</p>')+'</section>';
 if(r.technicalReady){
 $('weekly-result').insertAdjacentHTML('beforeend','<section class="weekly-section"><h3>Importar como plan personal</h3><p class="template-review-note">Se conservarán las opciones evaluadas. Activar crea una nueva versión si ya tienes un plan activo. El borrador manual del editor no se combina con esta importación.</p><div class="weekly-filters"><label>Nombre<input id="weekly-import-name" maxlength="120" value="'+escapeHtml(r.program.name)+'" required></label><label>Inicio del ciclo<input id="weekly-import-date" type="date" max="'+today()+'" value="'+today()+'" required></label></div><button type="button" class="button button-primary" data-week-action="prepare-import">Preparar importación</button><div id="weekly-import-result" aria-live="polite"></div></section>');
 }
 const stage=$('weekly-anatomy'),note=$('weekly-anatomy-note'),data=FitCoreWeeklySelector.mapRows(s);
 const svg=data.length?makePlanMuscleSvg({data},'week'):null;
 if(svg){stage.replaceChildren(svg);requestAnimationFrame(()=>{if(stage.contains(svg)&&weeklyUI.preview===r)fitPlanDayMuscleSvg(svg,stage);});}
 else stage.hidden=true;
 note.textContent=(!svg?'Mapa anatómico no disponible o sin datos individuales. ': 'Intensidad del color relativa al máximo de esta semana. ')+(!s.noDetectedMissingMuscleMappings?'Hay información anatómica individual incompleta.':'');
}
function weeklyImportLock(busy){
 weeklyUI.importBusy=busy;
 weekDialog().querySelectorAll('button,input,select').forEach(el=>{
  if(busy){el.dataset.weekWasDisabled=String(el.disabled);el.disabled=true;}
  else if(el.dataset.weekWasDisabled!=null){el.disabled=el.dataset.weekWasDisabled==='true';delete el.dataset.weekWasDisabled;}
 });
}
function preparedWeekDetails(draft){
 return '<details class="weekly-resolved"><summary>Revisar las sesiones y prescripciones definitivas</summary>'+draft.days.map(d=>{
 const activities=[...(d.exercises||[]).map(e=>{
  const target=e.targetDurationSeconds!=null?e.targetDurationSeconds+(e.targetDurationMaxSeconds!=null&&e.targetDurationMaxSeconds!==e.targetDurationSeconds?'–'+e.targetDurationMaxSeconds:'')+' s':e.reps+(e.repsMax!=null&&e.repsMax!==e.reps?'–'+e.repsMax:'')+' rep';
  const rir=e.targetRirMin!=null?' · RIR '+e.targetRirMin+(e.targetRirMax!=null&&e.targetRirMax!==e.targetRirMin?'–'+e.targetRirMax:''):'';
  return {order:e.exerciseOrder,title:e.exerciseVariantName||e.exerciseVariantCode,dose:e.sets+' series · '+target+(e.countingMode==='PER_SIDE'?' por lado':'')+rir+' · '+(e.restSeconds>0?'descanso '+e.restSeconds+' s':'temporizador apagado')};
 }),...(d.cardioBlocks||[]).map(c=>({order:c.blockOrder,title:(templateCardioNames[c.modality]||c.modality)+' · '+(templatePhaseNames[c.phase]||c.phase),dose:FitCoreTemplateSelector.duration(c.durationMinSeconds,c.durationMaxSeconds)+' · '+(friendly(c.intensity)||c.intensity)}))].sort((a,b)=>a.order-b.order);
 return '<article class="template-option"><strong>Día '+d.weekPosition+' · '+escapeHtml(d.name)+'</strong>'+activities.map(a=>'<p><strong>'+a.order+'. '+escapeHtml(a.title)+'</strong><br><small>'+escapeHtml(a.dose)+'</small></p>').join('')+(d.circuits||[]).map(c=>'<p><small>'+escapeHtml(c.name)+' · estaciones '+c.firstExerciseOrder+'–'+c.lastExerciseOrder+' · '+c.rounds+' rondas · '+c.transitionRestSeconds+' s entre estaciones · '+c.roundRestSeconds+' s entre rondas</small></p>').join('')+'</article>';
 }).join('')+'</details>';
}
function importNotice(message){const stage=$('weekly-import-result');if(stage)stage.innerHTML='<p class="template-state" role="status">'+escapeHtml(message)+'</p>';}
async function prepareWeeklyImport(){
 if(weeklyUI.importBusy||!weeklyUI.preview?.technicalReady||templatePlanSaveBusy)return;
 const name=$('weekly-import-name'),date=$('weekly-import-date');
 if(!name.reportValidity()||!date.reportValidity()||!name.value.trim())return;
 weeklyUI.prepared=null;
 const snap=weekSnapshot(),r=weeklyUI.preview,editor=planEditorSnapshot();
 if(planEditorDirty()){
  if(!await confirmAction('Cambios sin guardar','Al activar este programa se descartarán los cambios sin guardar del editor. ¿Continuar con la preparación?'))return;
  if(!weekCurrent(snap)||editor!==planEditorSnapshot())return;
 }
 try{
  weekReadBudgets();
  const selection=FitCoreWeeklySelector.payload(weeklyUI.inventory,weeklyUI.preferences,weeklyUI.days,weeklyUI.budgets,weeklyUI.weekly,weeklyUI.experience);
  selection.preferences=FitCoreWeeklySelector.pinnedChoices(r);
  const draft={selection,name:name.value.trim(),description:r.program.description||null,anchorDate:date.value};
  weeklyImportLock(true);importNotice('Preparando borrador…');
  const prepared=await api(weekVersionPath(r.program)+'/prepare-import',{method:'POST',body:JSON.stringify(draft)});
  if(!weekCurrent(snap)||editor!==planEditorSnapshot())return;
  if(prepared.draft.sourceWeekTemplateCode!==r.program.code||prepared.draft.sourceWeekTemplateVersion!==r.program.version)throw Error('Borrador de versión inesperada.');
  weeklyUI.prepared={prepared,draft,editor,snap};
  const stage=$('weekly-import-result');
  stage.innerHTML='<div class="weekly-confirm"><h3>Confirmar activación</h3><p>'+escapeHtml(prepared.activePlan?'Sustituirá el plan «'+prepared.activePlan.name+'» (v'+prepared.activePlan.version+'). Se conservará su historial.':'Se creará tu primer plan.')+'</p><p>'+escapeHtml(prepared.draft.name)+' · Inicio '+escapeHtml(prepared.draft.cycleAnchorDate)+' · '+prepared.draft.days.length+' sesiones</p><div class="weekly-calendar">'+Array.from({length:7},(_,i)=>{const d=prepared.draft.days.find(x=>x.weekPosition===i+1);return '<span class="weekly-day '+(!d?'is-rest':'')+'"><small>D'+(i+1)+'</small><span>'+escapeHtml(d?.name||'Descanso')+'</span></span>';}).join('')+'</div>'+preparedWeekDetails(prepared.draft)+'<ul class="weekly-issues">'+prepared.issues.map(i=>'<li class="weekly-issue"><strong>'+escapeHtml(weekIssueLabels[i.code]||i.code)+'</strong><small>'+escapeHtml(i.detail||'')+'</small></li>').join('')+'</ul><label class="template-capability"><input id="weekly-confirm-activation" type="checkbox">Confirmo que quiero activar este plan</label>'+(prepared.warningsRequireAcknowledgement?'<label class="template-capability"><input id="weekly-confirm-warnings" type="checkbox">He leído las advertencias de esta preparación</label>':'')+(prepared.internalCandidate?'<label class="template-capability"><input id="weekly-confirm-internal" type="checkbox">Entiendo que es un programa interno sin aprobación profesional</label>':'')+'<button type="button" class="button button-primary" data-week-action="confirm-import">Guardar y activar</button></div>';
 }catch(e){if(weekCurrent(snap))importNotice(e.message||'No se pudo preparar la importación.');}
 finally{weeklyImportLock(false);}
}
async function confirmWeeklyImport(){
 const ctx=weeklyUI.prepared;
 if(!ctx||weeklyUI.importBusy||templatePlanSaveBusy||!weekCurrent(ctx.snap))return;
 if(ctx.editor!==planEditorSnapshot()){weeklyUI.prepared=null;return importNotice('El editor cambió. Prepara la importación de nuevo.');}
 let body;
 try{body=FitCoreWeeklySelector.confirmationPayload(ctx.draft,ctx.prepared,{activation:$('weekly-confirm-activation')?.checked,warnings:$('weekly-confirm-warnings')?.checked,internal:$('weekly-confirm-internal')?.checked});}
 catch(e){return toast(e.message,true);}
 weeklyUI.prepared=null;weeklyImportLock(true);importNotice('Guardando plan…');
 try{
  const result=await api(weekVersionPath(weeklyUI.preview.program)+'/confirm-import',{method:'POST',body:JSON.stringify(body)});
  if(state.auth?.userId!==ctx.snap.owner)return;
  if(!result?.id||!result.active)throw Error('Respuesta de guardado inesperada.');
  if(!await loadActivePlan(true)){importNotice('Plan guardado. Cierra y recarga el plan activo antes de editar.');return;}
  if(weekCurrent(ctx.snap)){weeklyImportLock(false);weekDialog().close();}
  toast('Programa guardado y activado.');
 }catch(e){if(weekCurrent(ctx.snap))importNotice((e.message||'No se pudo confirmar.')+' Comprueba el plan activo y prepara de nuevo; no se reintentará automáticamente.');}
 finally{weeklyImportLock(false);}
}
function bindWeeklyProgramSelector(){
 const dialog=weekDialog(),content=$('weekly-program-content');
 $('plan-week-programs').addEventListener('click',()=>void openWeeklyPrograms());
 dialog.querySelectorAll('[data-week-close]').forEach(b=>b.addEventListener('click',()=>{if(!weeklyUI.importBusy)dialog.close();}));
 dialog.addEventListener('cancel',e=>{if(weeklyUI.importBusy)e.preventDefault();});
 dialog.addEventListener('close',()=>{weeklyUI.epoch++;weeklyUI.detail=null;weeklyUI.preview=null;weeklyUI.prepared=null;});
 $('weekly-program-back').addEventListener('click',()=>{weeklyUI.epoch++;weeklyUI.detail=null;weeklyUI.preview=null;renderWeeklyLibrary();});
 content.addEventListener('input',e=>{if(e.target.matches('#weekly-import-name,#weekly-import-date')){weeklyUI.prepared=null;importNotice('Prepara de nuevo tras cambiar los datos.');return;}if(e.target.id==='weekly-search'){weeklyUI.filters.query=e.target.value;renderWeeklyCards();}else if(e.target.matches('[data-week-budget],#weekly-budget')&&weeklyUI.detail){invalidateWeekly();}});
 content.addEventListener('change',e=>{
 if(weeklyUI.owner!==state.auth?.userId)return;const el=e.target;
 if(weeklyUI.mode==='library'){
 const fields={'weekly-goal':'goal','weekly-level':'level','weekly-version':'version'};
 if(fields[el.id])weeklyUI.filters[fields[el.id]]=el.value;
 else if(el.matches('[data-week-filter-day]'))weeklyUI.filters.days=[...content.querySelectorAll('[data-week-filter-day]:checked')].map(x=>Number(x.value));
 else return;renderWeeklyCards();return;
 }
 if(!weeklyUI.detail)return;
 if(el.matches('[data-week-capability]')){if(el.checked)weeklyUI.inventory.add(el.value);else weeklyUI.inventory.delete(el.value);invalidateWeekly();}
 else if(el.matches('[data-week-available]')){if(el.checked)weeklyUI.days.add(Number(el.value));else weeklyUI.days.delete(Number(el.value));invalidateWeekly();}
 else if(el.id==='weekly-experience'){weeklyUI.experience=el.value;invalidateWeekly();}
 else if(el.matches('[data-week-option]')){if(el.value==='auto')weeklyUI.preferences.delete(el.dataset.weekOption);else weeklyUI.preferences.set(el.dataset.weekOption,Number(el.value));void evaluateWeekly();}
 });
 content.addEventListener('click',e=>{
 const b=e.target.closest('button');if(!b||weeklyUI.owner!==state.auth?.userId)return;
 if(b.dataset.weekCode){void loadWeeklyDetail(b.dataset.weekCode,Number(b.dataset.weekVersion));return;}
 if(b.dataset.weekDay){weeklyUI.day=Number(b.dataset.weekDay);renderWeeklyDay();return;}
 switch(b.dataset.weekAction){case 'library':void loadWeeklyLibrary();break;case 'detail':if(weeklyUI.last)void loadWeeklyDetail(weeklyUI.last.code,weeklyUI.last.version);break;case 'evaluate':void evaluateWeekly();break;case 'reset':weeklyUI.preferences.clear();void evaluateWeekly();break;case 'prepare-import':void prepareWeeklyImport();break;case 'confirm-import':void confirmWeeklyImport();break;}
 });
}
