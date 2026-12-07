(function(root){
'use strict';
const categories={ALL:null,STRENGTH:['PUSH','PULL','LEGS','UPPER','LOWER','FULL_BODY','ARMS','CORE'],CONDITIONING:['CONDITIONING'],MIXED:['MIXED'],CARDIO:['CARDIO'],MOBILITY:['MOBILITY'],REST:['REST']};
function normalize(s){return String(s??'').trim().toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'');}
function filter(items,category,query){const types=categories[category],q=normalize(query);return items.filter(t=>(!types||types.includes(t.dayType))&&normalize([t.name,t.description,t.code].join(' ')).includes(q));}
function range(min,max){return min===max?String(min):min+'–'+max;}
function duration(min,max){const label=s=>s%60===0?s/60+' min':Math.floor(s/60)+' min '+s%60+' s';return min===max?label(min):min%60===0&&max%60===0?range(min/60,max/60)+' min':label(min)+' – '+label(max);}
function target(dose){return range(dose.min,dose.max)+(dose.unit==='SECONDS'?' s':' reps')+(dose.countingMode==='PER_SIDE'?' / lado':'');}
function primaryWork(detail){return detail.steps.filter(s=>!s.cardio&&s.options.length).map(s=>({code:s.options[0].variantCode,sets:s.options[0].dose.sets*(detail.circuits.find(c=>s.order>=c.firstOrder&&s.order<=c.lastOrder)?.rounds??1)}));}
function groups(detail){const result=[];for(const step of detail.steps){const circuit=detail.circuits.find(c=>step.order>=c.firstOrder&&step.order<=c.lastOrder);if(!circuit)result.push({step});else if(step.order===circuit.firstOrder)result.push({circuit,steps:detail.steps.filter(s=>s.order>=circuit.firstOrder&&s.order<=circuit.lastOrder)});}return result;}
function requiredCapabilities(detail){return [...new Set(detail.steps.flatMap(s=>s.cardio?s.cardio.required:s.options.flatMap(o=>o.required)))].sort();}
function selectedWork(resolution){return resolution.steps.filter(s=>s.selected).map(s=>({code:s.selected.variantCode,sets:s.selected.dose.sets*(resolution.circuits.find(c=>s.order>=c.firstOrder&&s.order<=c.lastOrder)?.rounds??1)}));}
function previewPayload(inventory,preferences){return {inventory:[...new Set(inventory)].sort(),preferences:[...preferences.entries()].sort((a,b)=>a[0]-b[0]).map(([stepOrder,optionOrder])=>({stepOrder,optionOrder}))};}
function draftDay(detail,preview,inventory){
    const t=detail.template,r=preview?.resolution;
    if(!preview?.readyForGeneration||!r?.fullyAvailable||r.blockedOrders.length||r.code!==t.code||r.version!==t.version)
        throw Error('Confirma una plantilla compatible antes de añadirla.');
    const exercises=[],cardioBlocks=[],preferences=new Map();
    for(const step of r.steps){
        if(step.cardio){
            const c=step.cardio;
            if(c.status!=='AVAILABLE')throw Error('Cardio no disponible.');
            cardioBlocks.push({blockOrder:step.order,modality:c.modality,phase:c.phase,intensity:c.intensity,
                durationMinSeconds:c.minSeconds,durationMaxSeconds:c.maxSeconds,targetDistanceMeters:c.targetDistanceMeters??null,instructions:c.instructions??null});
        }else{
            const o=step.selected;
            if(!o||o.status!=='AVAILABLE')throw Error('Hay ejercicios sin resolver.');
            const d=o.dose,timed=d.unit==='SECONDS';
            preferences.set(step.order,o.optionOrder);
            exercises.push({exerciseVariantCode:o.variantCode,sets:d.sets,reps:timed?null:d.min,
                repsMax:!timed&&d.max!==d.min?d.max:null,targetDurationSeconds:timed?d.min:null,
                targetDurationMaxSeconds:timed&&d.max!==d.min?d.max:null,targetDistanceMeters:null,
                restSeconds:d.restSeconds,targetRirMin:d.rirMin??null,targetRirMax:d.rirMax??null,countingMode:d.countingMode,
                executionInstructions:o.rationale??null,requirementNotes:o.requirementNotes??null});
        }
    }
    const circuits=r.circuits.map(c=>({name:c.name,firstExerciseOrder:c.firstOrder,lastExerciseOrder:c.lastOrder,rounds:c.rounds,
        transitionRestSeconds:c.transitionRestSeconds,roundRestSeconds:c.roundRestSeconds,instructions:c.instructions??null}));
    return {name:t.name,dayType:t.dayType,dayTypeManual:true,sourceTemplateCode:t.code,sourceTemplateVersion:t.version,
        exercises,cardioBlocks,circuits,templateImport:{code:t.code,version:t.version,...previewPayload(inventory,preferences)}};
}
const api=Object.freeze({categories,filter,range,duration,target,primaryWork,groups,requiredCapabilities,selectedWork,previewPayload,draftDay});
if(typeof module==='object'&&module.exports)module.exports=api;else root.FitCoreTemplateSelector=api;
})(typeof globalThis!=='undefined'?globalThis:this);

const templateSelector={epoch:0,owner:null,mode:'choice',items:[],filter:'ALL',query:'',detail:null,last:null,inventory:new Set(),preferences:new Map(),preview:null};
const templateCategoryLabels={ALL:'Todas',STRENGTH:'Fuerza',CONDITIONING:'Circuitos',MIXED:'Mixto',CARDIO:'Cardio',MOBILITY:'Movilidad',REST:'Descanso'};
const templateCardioNames={WALK:'Caminata',RUN:'Carrera',TRAIL_RUN:'Carrera por montaña',TREADMILL_WALK:'Caminata en cinta',TREADMILL_RUN:'Carrera en cinta',BIKE:'Bicicleta',STATIONARY_BIKE:'Bicicleta estática'};
const templatePhaseNames={WARM_UP:'Calentamiento',MAIN:'Actividad principal',COOL_DOWN:'Vuelta a la calma'};
const templateIntensityNames={EASY:'Suave',MODERATE:'Moderada',VIGOROUS:'Intensa'};
function templateDialog(){return $('template-selector-dialog');}
function templateCurrent(epoch,owner){return templateDialog().open&&templateSelector.epoch===epoch&&state.auth?.userId===owner;}
function templatePath(owner){return '/api/users/'+encodeURIComponent(owner)+'/workout-templates';}
function templateTitle(title,subtitle,back){$('template-selector-title').textContent=title;$('template-selector-subtitle').textContent=subtitle;$('template-selector-back').hidden=!back;}
function openTemplateSelector(){
    syncPlanEditor();
    Object.assign(templateSelector,{epoch:templateSelector.epoch+1,owner:state.auth?.userId,mode:'choice',items:[],filter:'ALL',query:'',detail:null,last:null,inventory:new Set(),preferences:new Map(),preview:null});
    renderTemplateChoice();
    templateDialog().showModal();
}
function renderTemplateChoice(){
    templateSelector.epoch++;templateSelector.mode='choice';
    templateTitle('Añadir día','Elige cómo preparar tu sesión.',false);
    $('template-selector-content').innerHTML='<div class="template-choice-grid"><button type="button" class="template-choice" data-template-action="manual"><span class="template-icon">＋</span><strong>Desde cero</strong><small>Configura tus propios ejercicios y objetivos.</small><span class="template-choice-link">Crear día manual →</span></button><button type="button" class="template-choice" data-template-action="library"><span class="template-icon">'+planDayIcon('FULL_BODY')+'</span><strong>Plantillas predeterminadas</strong><small>Explora sesiones estructuradas por objetivo y tipo de entrenamiento.</small><span class="template-choice-link">Explorar biblioteca →</span></button></div>';
}
async function loadTemplateLibrary(){
    const owner=state.auth?.userId,epoch=++templateSelector.epoch;
    templateSelector.mode='library';templateSelector.owner=owner;
    templateTitle('Plantillas de entrenamiento','Explora las sesiones disponibles.',true);
    $('template-selector-content').innerHTML='<p class="template-state" role="status">Cargando plantillas…</p>';
    try{
        if(owner==null)throw Error('Inicia sesión para consultar las plantillas.');
        const items=await api(templatePath(owner));
        if(!templateCurrent(epoch,owner))return;
        if(!Array.isArray(items))throw Error('Respuesta de plantillas no válida.');
        templateSelector.items=items;renderTemplateLibrary();
    }catch(error){if(templateCurrent(epoch,owner))templateError(error,'library');}
}
function templateError(error,retry){
    $('template-selector-content').innerHTML='<div class="template-state" role="alert"><strong>No se pudo cargar la información</strong><p>'+escapeHtml(error.message||'Error de conexión')+'</p><button type="button" class="button button-secondary" data-template-action="'+retry+'">Reintentar</button></div>';
}
function templateStats(t){
    const labels=[];
    if(t.exerciseCount)labels.push(t.exerciseCount+' ejercicio'+(t.exerciseCount===1?'':'s'),t.plannedExerciseSets+' series');
    if(t.circuitCount)labels.push(t.circuitCount+' circuito'+(t.circuitCount===1?'':'s'));
    if(t.cardioBlockCount)labels.push(FitCoreTemplateSelector.duration(t.cardioMinSeconds,t.cardioMaxSeconds)+' de cardio');
    return labels.join(' · ')||'Sin actividad obligatoria';
}
function renderTemplateLibrary(){
    templateTitle('Plantillas de entrenamiento','Elige una sesión para consultar sus objetivos.',true);
    templateSelector.mode='library';
    $('template-selector-content').innerHTML='<div class="template-library-toolbar"><label for="template-search">Buscar plantilla</label><input id="template-search" type="search" maxlength="120" placeholder="Ej. cuerpo completo" value="'+escapeHtml(templateSelector.query)+'"><div class="template-filter-row" role="group" aria-label="Tipo de entrenamiento">'+Object.entries(templateCategoryLabels).map(([key,label])=>'<button type="button" data-template-filter="'+key+'" aria-pressed="'+(templateSelector.filter===key)+'">'+label+'</button>').join('')+'</div></div><div id="template-library-grid" class="template-library-grid"></div><p id="template-library-count" class="template-library-count" role="status"></p><p class="template-review-note">Biblioteca de desarrollo · Prescripciones pendientes de revisión profesional deportiva.</p>';
    renderTemplateCards();
}
function renderTemplateCards(){
    const items=FitCoreTemplateSelector.filter(templateSelector.items,templateSelector.filter,templateSelector.query);
    $('template-library-grid').innerHTML=items.map(t=>'<button type="button" class="template-library-card" data-template-code="'+escapeHtml(t.code)+'" data-template-version="'+Number(t.version)+'"><span class="template-card-top"><span class="template-icon">'+planDayIcon(t.dayType)+'</span><span aria-hidden="true">›</span></span><strong>'+escapeHtml(t.name)+'</strong><small>'+escapeHtml(templateStats(t))+'</small><span class="template-level">'+escapeHtml(t.experienceLevel==='BEGINNER'?'Principiante':friendly(t.experienceLevel))+'</span></button>').join('')||'<p class="template-state">No hay plantillas que coincidan con los filtros.</p>';
    $('template-library-count').textContent=items.length+' de '+templateSelector.items.length+' plantillas';
    templateDialog().querySelectorAll('[data-template-filter]').forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.templateFilter===templateSelector.filter)));
}
async function loadTemplateDetail(code,version){
    const owner=templateSelector.owner,epoch=++templateSelector.epoch;
    templateSelector.mode='detail';templateSelector.last={code,version};templateSelector.detail=null;templateSelector.preferences=new Map();templateSelector.preview=null;
    templateTitle('Detalle de plantilla','Consultando prescripciones…',true);
    $('template-selector-content').innerHTML='<p class="template-state" role="status">Cargando detalle…</p>';
    try{
        const detail=await api(templatePath(owner)+'/'+encodeURIComponent(code)+'/versions/'+encodeURIComponent(version));
        if(!templateCurrent(epoch,owner))return;
        templateSelector.detail=detail;renderTemplateDetail(detail);
        void renderTemplateAnatomy(detail,epoch,owner);
    }catch(error){if(templateCurrent(epoch,owner))templateError(error,'retry-detail');}
}
function templateOptionMarkup(option,station){
    const dose=option.dose;
    const label=option.variantName||option.exerciseName||option.variantCode;
    return '<div class="template-option"><div class="template-option-title"><strong>'+escapeHtml(label)+'</strong><small>'+escapeHtml(option.exerciseName||'')+'</small></div><div class="template-dose"><span>'+dose.sets+(station?' serie/ronda':dose.sets===1?' serie':' series')+'</span><span>'+escapeHtml(FitCoreTemplateSelector.target(dose))+'</span>'+(dose.rirMin!=null?'<span>RIR '+escapeHtml(FitCoreTemplateSelector.range(dose.rirMin,dose.rirMax))+'</span>':'')+'<span>'+ (station?'Descanso del circuito':dose.restSeconds+' s descanso')+'</span></div>'+plannedCueMarkup(option.rationale,option.requirementNotes)+'</div>';
}
function templateStepMarkup(step,station=false){
    if(step.cardio){const c=step.cardio;
        return '<article class="template-step template-cardio-step"><span class="template-step-number">'+step.order+'</span><div><small>'+escapeHtml(templatePhaseNames[c.phase]||c.phase)+'</small><strong>'+escapeHtml(templateCardioNames[c.modality]||c.modality)+'</strong><div class="template-dose"><span>'+escapeHtml(FitCoreTemplateSelector.duration(c.durationMinSeconds,c.durationMaxSeconds))+'</span><span>'+escapeHtml(templateIntensityNames[c.intensity]||c.intensity)+'</span>'+(c.targetDistanceMeters!=null?'<span>'+escapeHtml(String(c.targetDistanceMeters))+' m</span>':'')+'</div>'+plannedCueMarkup(c.instructions,null)+'</div></article>';}
    const [main,...alternatives]=step.options;
    return '<article class="template-step"><span class="template-step-number">'+step.order+'</span><div>'+templateOptionMarkup(main,station)+(alternatives.length?'<details class="template-alternatives"><summary>'+alternatives.length+' alternativa'+(alternatives.length===1?'':'s')+'</summary>'+alternatives.map(o=>templateOptionMarkup(o,station)).join('')+'</details>':'')+'</div></article>';
}
function renderTemplateDetail(detail){
    const t=detail.template;
    templateTitle(t.name,'Principiante · Versión '+t.version,true);
    const groups=FitCoreTemplateSelector.groups(detail);
    $('template-selector-content').innerHTML='<div class="template-detail-layout"><section class="template-detail-main"><p class="template-description">'+escapeHtml(t.description||'')+'</p><div class="template-detail-metrics"><span><strong>'+t.exerciseCount+'</strong> ejercicios</span><span><strong>'+t.plannedExerciseSets+'</strong> series</span><span><strong>'+t.alternativeCount+'</strong> alternativas</span></div><h3>Sesión planificada</h3>'+(groups.length?groups.map(g=>g.step?templateStepMarkup(g.step):'<section class="template-circuit"><header><span class="template-icon">'+planDayIcon('CONDITIONING')+'</span><div><strong>'+escapeHtml(g.circuit.name)+'</strong><small>'+g.circuit.rounds+' rondas · '+g.steps.length+' estaciones</small></div></header><div class="template-dose"><span>'+g.circuit.transitionRestSeconds+' s entre estaciones</span><span>'+g.circuit.roundRestSeconds+' s entre rondas</span></div>'+plannedCueMarkup(g.circuit.instructions,null)+g.steps.map(s=>templateStepMarkup(s,true)).join('')+'</section>').join(''):'<p class="template-state">Día de recuperación. Sin actividad obligatoria.</p>')+'</section><aside class="template-detail-aside"><h3>Resumen muscular</h3><div id="template-anatomy" class="template-anatomy"></div><p id="template-anatomy-caption" role="status">Calculando activaciones…</p><div id="template-muscle-list"></div><p class="template-review-note">Vista de las opciones principales; el material no está confirmado.</p></aside></div><p class="template-review-note">Plantilla en revisión profesional. Confirma el equipamiento para adaptar la sesión y añadirla al borrador.</p><div class="template-adapt-actions"><button type="button" class="button button-primary" data-template-action="equipment">Configurar equipamiento y alternativas</button></div>';
}
async function renderTemplateAnatomy(detail,epoch,owner,resolution=null){
    const work=resolution?FitCoreTemplateSelector.selectedWork(resolution):FitCoreTemplateSelector.primaryWork(detail);
    const result=await calculateExerciseMuscles(work);
    if(!templateCurrent(epoch,owner)||templateSelector.detail!==detail)return;
    const stage=$('template-anatomy'),caption=$('template-anatomy-caption'),list=$('template-muscle-list');
    if(!stage||!caption||!list)return;
    if(!result.data.length){stage.hidden=true;caption.textContent=result.failed?'Activaciones no disponibles.':'Sin activaciones musculares de fuerza registradas.';return;}
    const svg=makePlanMuscleSvg(result,'day');
    if(svg){stage.replaceChildren(svg);requestAnimationFrame(()=>{if(templateCurrent(epoch,owner)&&stage.contains(svg))fitPlanDayMuscleSvg(svg,stage);});}
    else stage.hidden=true;
    caption.textContent=result.failed?'Resumen parcial: faltan activaciones de algunos ejercicios.':resolution?(resolution.fullyAvailable?'Activaciones previstas de las opciones seleccionadas.':'Resumen parcial de las opciones compatibles.'):'Activaciones previstas de las opciones principales.';
    list.innerHTML=result.data.slice(0,6).map(m=>'<div class="template-muscle-row"><span>'+escapeHtml(m.name)+'</span><small>'+ (m.role==='PRIMARY'?'Principal':'Secundario')+'</small></div>').join('');
}
function bindTemplateSelector(){
    const dialog=templateDialog(),content=$('template-selector-content');
    dialog.addEventListener('close',()=>{templateSelector.epoch++;templateSelector.detail=null;});
    dialog.querySelectorAll('[data-template-close]').forEach(b=>b.addEventListener('click',()=>dialog.close()));
    $('template-selector-back').addEventListener('click',()=>{
        if(templateSelector.mode==='equipment'&&templateSelector.detail){templateSelector.epoch++;templateSelector.preview=null;templateSelector.mode='detail';renderTemplateDetail(templateSelector.detail);void renderTemplateAnatomy(templateSelector.detail,templateSelector.epoch,templateSelector.owner);}
        else if(templateSelector.mode==='detail'){templateSelector.epoch++;templateSelector.detail=null;renderTemplateLibrary();}
        else renderTemplateChoice();
    });
    content.addEventListener('input',event=>{if(event.target.id==='template-search'){templateSelector.query=event.target.value;renderTemplateCards();}});
    content.addEventListener('change',event=>{
        const el=event.target;
        if(templateSelector.mode!=='equipment'||state.auth?.userId!==templateSelector.owner)return;
        if(el.matches('[data-template-capability]')){
            if(el.checked)templateSelector.inventory.add(el.value);else templateSelector.inventory.delete(el.value);
            invalidateTemplatePreview();
        }else if(el.matches('[data-template-option]')){
            const step=Number(el.dataset.templateOption);
            if(el.value==='auto')templateSelector.preferences.delete(step);else templateSelector.preferences.set(step,Number(el.value));
            void requestTemplatePreview();
        }
    });
    content.addEventListener('click',event=>{
        const b=event.target.closest('button');if(!b)return;
        if(b.dataset.templateAction==='manual'){dialog.close();openPlanNewDayDialog();return;}
        if(b.dataset.templateAction==='equipment'){renderTemplateEquipment();return;}
        if(b.dataset.templateAction==='evaluate'){void requestTemplatePreview();return;}
        if(b.dataset.templateAction==='add-day'){appendConfirmedTemplateDay();return;}
        if(b.dataset.templateAction==='reset-preferences'){templateSelector.preferences.clear();void requestTemplatePreview();return;}
        if(b.dataset.templateAction==='library'){void loadTemplateLibrary();return;}
        if(b.dataset.templateAction==='retry-detail'&&templateSelector.last){void loadTemplateDetail(templateSelector.last.code,templateSelector.last.version);return;}
        if(b.dataset.templateFilter){templateSelector.filter=b.dataset.templateFilter;renderTemplateCards();return;}
        if(b.dataset.templateCode){void loadTemplateDetail(b.dataset.templateCode,Number(b.dataset.templateVersion));}
    });
}

const templateCapabilityGroups=[
 ['Espacio y apoyos',{FLOOR_SPACE:'Espacio cómodo en el suelo',STANDING_SPACE:'Espacio seguro de pie',WALL:'Pared estable',STABLE_SEAT:'Asiento estable',STABLE_HAND_SUPPORT:'Apoyo estable para las manos',ANKLE_ANCHOR:'Anclaje de tobillo'}],
 ['Pesos libres y bancos',{DUMBBELLS:'Mancuernas',EZ_BAR:'Barra Z',COMPATIBLE_WEIGHT_PLATES:'Discos compatibles',FLAT_BENCH:'Banco plano',INCLINE_BENCH:'Banco inclinado'}],
 ['Máquinas de musculación',{CHEST_PRESS_MACHINE:'Press de pecho',INCLINE_CHEST_PRESS_MACHINE:'Press de pecho inclinado',SHOULDER_PRESS_MACHINE:'Press de hombros',LATERAL_RAISE_MACHINE:'Elevaciones laterales',REAR_DELT_MACHINE:'Deltoides posteriores',NEUTRAL_ROW_MACHINE:'Remo neutro',SELECTORIZED_LEG_PRESS:'Prensa selectorizada',PLATE_LOADED_LEG_PRESS:'Prensa de discos',SEATED_LEG_CURL_MACHINE:'Curl femoral sentado',PRONE_LEG_CURL_MACHINE:'Curl femoral tumbado',LEG_EXTENSION_MACHINE:'Extensión de piernas',HIP_THRUST_MACHINE:'Hip thrust',CALF_RAISE_MACHINE:'Gemelos de pie'}],
 ['Poleas y accesorios',{HIGH_CABLE:'Polea alta',LOW_CABLE:'Polea baja',LAT_PULLDOWN_STATION:'Estación de jalón',NEUTRAL_PULLDOWN_HANDLE:'Agarre neutro de jalón',PULLDOWN_BAR:'Barra de jalón',SEATED_CABLE_ROW_STATION:'Estación de remo sentado',NEUTRAL_ROW_HANDLE:'Agarre neutro de remo',ROPE_ATTACHMENT:'Cuerda de polea',STRAIGHT_BAR_ATTACHMENT:'Barra recta de polea',PULL_UP_BAR:'Barra de dominadas',PARALLEL_BARS:'Barras paralelas',CAPTAINS_CHAIR:'Silla romana'}],
 ['Bandas',{RESISTANCE_BAND:'Banda elástica',SECURE_LOW_BAND_ANCHOR:'Anclaje bajo seguro para banda'}],
 ['Cardio',{SAFE_WALKING_SURFACE:'Superficie segura para caminar',SAFE_RUNNING_SURFACE:'Superficie segura para correr',SAFE_TRAIL:'Sendero seguro',TREADMILL:'Cinta de correr',OUTDOOR_BIKE:'Bicicleta exterior',STATIONARY_BIKE:'Bicicleta estática'}]
];
const templateCapabilityLabels=Object.assign({},...templateCapabilityGroups.map(g=>g[1]));
function templateCapabilityLabel(code){return templateCapabilityLabels[code]||code;}
function renderTemplateEquipment(){
    const detail=templateSelector.detail;
    if(!detail||state.auth?.userId!==templateSelector.owner)return;
    templateSelector.epoch++;templateSelector.mode='equipment';templateSelector.preview=null;
    templateTitle('Adaptar '+detail.template.name,'Confirma el material y los apoyos que realmente puedes utilizar.',true);
    const relevant=FitCoreTemplateSelector.requiredCapabilities(detail);
    const remaining=new Set(relevant);
    const groups=templateCapabilityGroups.map(([name,labels])=>[name,Object.keys(labels).filter(k=>remaining.delete(k))]);
    if(remaining.size)groups.push(['Otros requisitos',[...remaining]]);
    const check=k=>'<label class="template-capability"><input type="checkbox" data-template-capability value="'+escapeHtml(k)+'" '+(templateSelector.inventory.has(k)?'checked':'')+'><span>'+escapeHtml(templateCapabilityLabel(k))+'</span></label>';
    $('template-selector-content').innerHTML='<p class="template-description">Solo se muestran requisitos de esta plantilla y sus alternativas. No se presupone que dispongas de material por entrenar en un gimnasio o en casa. Confirma los elementos que sean adecuados y seguros.</p><div class="template-inventory-grid">'+(relevant.length?groups.filter(g=>g[1].length).map(([name,keys])=>'<fieldset><legend>'+escapeHtml(name)+'</legend>'+keys.map(check).join('')+'</fieldset>').join(''):'<p>Esta plantilla no exige equipamiento.</p>')+'</div><div class="template-adapt-actions"><span id="template-inventory-count"></span><button type="button" class="button button-primary" data-template-action="evaluate">Adaptar plantilla</button></div><div id="template-equipment-result" aria-live="polite"></div><p class="template-review-note">Selección temporal de esta ventana. No se guarda un perfil de equipamiento ni se modifica tu plan.</p>';
    invalidateTemplatePreview();
}
function invalidateTemplatePreview(){
    templateSelector.epoch++;templateSelector.preview=null;
    const relevant=FitCoreTemplateSelector.requiredCapabilities(templateSelector.detail);
    $('template-inventory-count').textContent=relevant.filter(k=>templateSelector.inventory.has(k)).length+' de '+relevant.length+' requisitos confirmados';
    $('template-equipment-result').innerHTML='<p class="template-state">Pulsa Adaptar plantilla para evaluar la selección'+(templateSelector.preferences.size?' y las preferencias manuales conservadas':'')+'.</p>';
}
async function requestTemplatePreview(){
    const detail=templateSelector.detail,owner=templateSelector.owner;
    if(!detail||state.auth?.userId!==owner||templateSelector.mode!=='equipment')return;
    const epoch=++templateSelector.epoch;
    templateSelector.preview=null;
    const payload=FitCoreTemplateSelector.previewPayload(templateSelector.inventory,templateSelector.preferences);
    $('template-equipment-result').innerHTML='<p class="template-state" role="status">Evaluando equipamiento y alternativas…</p>';
    try{
        const t=detail.template;
        const result=await api(templatePath(owner)+'/'+encodeURIComponent(t.code)+'/versions/'+encodeURIComponent(t.version)+'/preview',{method:'POST',body:JSON.stringify(payload)});
        if(!templateCurrent(epoch,owner)||templateSelector.detail!==detail)return;
        templateSelector.preview=result;
        renderTemplateEquipmentResult(detail,result);
        void renderTemplateAnatomy(detail,epoch,owner,result.resolution);
    }catch(error){
        if(templateCurrent(epoch,owner))$('template-equipment-result').innerHTML='<p class="template-state" role="alert">'+escapeHtml(error.message||'No se pudo evaluar la plantilla')+'</p><button type="button" class="button button-secondary" data-template-action="evaluate">Reintentar</button>';
    }
}
function templateMissing(missing){return missing.length?'<small class="template-missing">Falta: '+escapeHtml(missing.map(templateCapabilityLabel).join(', '))+'</small>':'';}
function templateResolvedStep(step,detail,station=false){
    const original=detail.steps.find(s=>s.order===step.order);
    if(step.cardio){
        const c=step.cardio;
        return '<article class="template-step"><span class="template-step-number">'+step.order+'</span><div><strong>'+escapeHtml(templateCardioNames[c.modality]||c.modality)+'</strong><small>'+escapeHtml(templatePhaseNames[c.phase]||c.phase)+' · '+escapeHtml(FitCoreTemplateSelector.duration(c.minSeconds,c.maxSeconds))+'</small><small>'+ (c.status==='AVAILABLE'?'Compatible':'No disponible')+'</small>'+templateMissing(c.missing)+plannedCueMarkup(c.instructions,null)+'</div></article>';
    }
    const label=o=>{const x=original.options.find(v=>v.optionOrder===o.optionOrder);return x?.variantName||x?.exerciseName||o.variantCode;};
    const preferred=templateSelector.preferences.get(step.order);
    const chosen=step.selected;
    const options=step.options.map(o=>'<option value="'+o.optionOrder+'" '+(preferred===o.optionOrder?'selected':'')+' '+(o.status!=='AVAILABLE'&&preferred!==o.optionOrder?'disabled':'')+'>'+escapeHtml(label(o)+(o.status==='AVAILABLE'?'':' · No disponible'))+'</option>').join('');
    return '<article class="template-step"><span class="template-step-number">'+step.order+'</span><div>'+ (chosen?templateOptionMarkup({...chosen,variantName:label(chosen)},station):'<strong class="template-missing">Sin opción seleccionada compatible</strong>')+
        '<label class="template-option-select">Selección de ejercicio<select data-template-option="'+step.order+'"><option value="auto" '+(preferred==null?'selected':'')+'>Automática · primera compatible</option>'+options+'</select></label>'+
        '<details class="template-alternatives"><summary>Disponibilidad de opciones</summary>'+step.options.map(o=>'<div class="template-option"><strong>'+escapeHtml(label(o))+'</strong><small>'+escapeHtml(FitCoreTemplateSelector.target(o.dose))+' · '+(o.status==='AVAILABLE'?'Compatible':'No disponible')+'</small>'+templateMissing(o.missing)+plannedCueMarkup(o.rationale,o.requirementNotes)+'</div>').join('')+'</details></div></article>';
}
function renderTemplateEquipmentResult(detail,result){
    const r=result.resolution,blocked=r.blockedOrders.length;
    const groups=FitCoreTemplateSelector.groups(r);
    const issues=result.issues.filter(i=>i.severity!=='ERROR').map(i=>{
        const msg={EQUIPMENT_UNAVAILABLE:'Material no disponible',PREFERRED_OPTION_UNAVAILABLE:'La alternativa elegida ya no está disponible. Selecciona otra opción o vuelve al modo automático.',DUPLICATE_SELECTED_VARIANT:'El mismo ejercicio se ha seleccionado dos veces. Elige otra alternativa.',VARIANT_REUSED:'Hay variantes reutilizadas entre posiciones.'}[i.code]||'Revisión recomendada: '+i.code;
        return '<p class="template-review-note">'+(i.step!=null?'Paso '+i.step+' · ':'')+escapeHtml(msg)+'</p>';
    }).join('');
    $('template-equipment-result').innerHTML='<section class="template-compatibility"><h3>'+ (result.readyForGeneration?'Equipamiento compatible':'Plantilla pendiente de resolver')+'</h3><p>'+ (r.steps.length-blocked)+' de '+r.steps.length+' posiciones disponibles'+(result.readyForGeneration?'':' · No se puede generar todavía')+'</p>'+issues+'<button type="button" class="button button-secondary" data-template-action="reset-preferences">Restablecer selección automática</button></section><div class="template-detail-layout"><section>'+ (groups.length?groups.map(g=>g.step?templateResolvedStep(g.step,detail):'<section class="template-circuit"><header><span class="template-icon">'+planDayIcon('CONDITIONING')+'</span><strong>'+escapeHtml(g.circuit.name)+' · '+g.circuit.rounds+' rondas</strong></header><div class="template-dose"><span>'+g.circuit.transitionRestSeconds+' s entre estaciones</span><span>'+g.circuit.roundRestSeconds+' s entre rondas</span></div>'+plannedCueMarkup(g.circuit.instructions,null)+g.steps.map(s=>templateResolvedStep(s,detail,true)).join('')+'</section>').join(''):'<p>Día de descanso sin actividad obligatoria.</p>')+'</section><aside class="template-detail-aside"><h3>Resumen muscular adaptado</h3><div id="template-anatomy" class="template-anatomy"></div><p id="template-anatomy-caption" role="status">Calculando activaciones…</p><div id="template-muscle-list"></div></aside></div><p class="template-review-note">La compatibilidad del material no garantiza la idoneidad física. Plantilla pendiente de revisión profesional. Los cambios manuales posteriores no se evaluarán automáticamente.</p><div class="template-adapt-actions"><span>Se añadirá una copia editable. No se guardará el plan todavía.</span><button type="button" class="button button-primary" data-template-action="add-day" '+(result.readyForGeneration?'':'disabled')+'>Añadir día al plan</button></div>';
}

function appendConfirmedTemplateDay(){
    const detail=templateSelector.detail,preview=templateSelector.preview;
    if(templateSelector.mode!=='equipment'||!detail||!preview||!templateCurrent(templateSelector.epoch,templateSelector.owner))return;
    try{
        const day=FitCoreTemplateSelector.draftDay(detail,preview,templateSelector.inventory);
        syncPlanEditor();
        // Only replace the pristine placeholder created automatically when there is no active plan.
        const first=state.planDays[0];
        if(!state.activePlan&&state.planDays.length===1&&first.initialPlaceholder&&
                first.name==='Nueva sesión'&&first.dayType==='FULL_BODY'&&first.dayTypeManual===false&&
                !first.exercises.length&&!first.cardioBlocks?.length&&!first.circuits?.length)state.planDays=[];
        if(!addPlanDay(day))return;
        templateDialog().close();
        toast('Plantilla añadida al borrador. Guarda el plan cuando termines.');
    }catch(error){toast(error.message,true);}
}
