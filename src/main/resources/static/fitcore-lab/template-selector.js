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
const api=Object.freeze({categories,filter,range,duration,target,primaryWork,groups});
if(typeof module==='object'&&module.exports)module.exports=api;else root.FitCoreTemplateSelector=api;
})(typeof globalThis!=='undefined'?globalThis:this);

const templateSelector={epoch:0,owner:null,mode:'choice',items:[],filter:'ALL',query:'',detail:null,last:null};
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
    Object.assign(templateSelector,{epoch:templateSelector.epoch+1,owner:state.auth?.userId,mode:'choice',items:[],filter:'ALL',query:'',detail:null,last:null});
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
    templateSelector.mode='detail';templateSelector.last={code,version};templateSelector.detail=null;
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
    $('template-selector-content').innerHTML='<div class="template-detail-layout"><section class="template-detail-main"><p class="template-description">'+escapeHtml(t.description||'')+'</p><div class="template-detail-metrics"><span><strong>'+t.exerciseCount+'</strong> ejercicios</span><span><strong>'+t.plannedExerciseSets+'</strong> series</span><span><strong>'+t.alternativeCount+'</strong> alternativas</span></div><h3>Sesión planificada</h3>'+(groups.length?groups.map(g=>g.step?templateStepMarkup(g.step):'<section class="template-circuit"><header><span class="template-icon">'+planDayIcon('CONDITIONING')+'</span><div><strong>'+escapeHtml(g.circuit.name)+'</strong><small>'+g.circuit.rounds+' rondas · '+g.steps.length+' estaciones</small></div></header><div class="template-dose"><span>'+g.circuit.transitionRestSeconds+' s entre estaciones</span><span>'+g.circuit.roundRestSeconds+' s entre rondas</span></div>'+plannedCueMarkup(g.circuit.instructions,null)+g.steps.map(s=>templateStepMarkup(s,true)).join('')+'</section>').join(''):'<p class="template-state">Día de recuperación. Sin actividad obligatoria.</p>')+'</section><aside class="template-detail-aside"><h3>Resumen muscular</h3><div id="template-anatomy" class="template-anatomy"></div><p id="template-anatomy-caption" role="status">Calculando activaciones…</p><div id="template-muscle-list"></div><p class="template-review-note">Vista de las opciones principales; el material no está confirmado.</p></aside></div><p class="template-review-note">Plantilla en revisión profesional. La configuración de equipamiento y la incorporación al plan se habilitarán en una fase posterior.</p>';
}
async function renderTemplateAnatomy(detail,epoch,owner){
    const work=FitCoreTemplateSelector.primaryWork(detail);
    const result=await calculateExerciseMuscles(work);
    if(!templateCurrent(epoch,owner)||templateSelector.detail!==detail)return;
    const stage=$('template-anatomy'),caption=$('template-anatomy-caption'),list=$('template-muscle-list');
    if(!stage||!caption||!list)return;
    if(!result.data.length){stage.hidden=true;caption.textContent=result.failed?'Activaciones no disponibles.':'Sin activaciones musculares de fuerza registradas.';return;}
    const svg=makePlanMuscleSvg(result,'day');
    if(svg){stage.replaceChildren(svg);requestAnimationFrame(()=>{if(templateCurrent(epoch,owner)&&stage.contains(svg))fitPlanDayMuscleSvg(svg,stage);});}
    else stage.hidden=true;
    caption.textContent=result.failed?'Resumen parcial: faltan activaciones de algunos ejercicios.':'Activaciones previstas de las opciones principales.';
    list.innerHTML=result.data.slice(0,6).map(m=>'<div class="template-muscle-row"><span>'+escapeHtml(m.name)+'</span><small>'+ (m.role==='PRIMARY'?'Principal':'Secundario')+'</small></div>').join('');
}
function bindTemplateSelector(){
    const dialog=templateDialog(),content=$('template-selector-content');
    dialog.addEventListener('close',()=>{templateSelector.epoch++;templateSelector.detail=null;});
    dialog.querySelectorAll('[data-template-close]').forEach(b=>b.addEventListener('click',()=>dialog.close()));
    $('template-selector-back').addEventListener('click',()=>{
        if(templateSelector.mode==='detail'){templateSelector.epoch++;templateSelector.detail=null;renderTemplateLibrary();}
        else renderTemplateChoice();
    });
    content.addEventListener('input',event=>{if(event.target.id==='template-search'){templateSelector.query=event.target.value;renderTemplateCards();}});
    content.addEventListener('click',event=>{
        const b=event.target.closest('button');if(!b)return;
        if(b.dataset.templateAction==='manual'){dialog.close();openPlanNewDayDialog();return;}
        if(b.dataset.templateAction==='library'){void loadTemplateLibrary();return;}
        if(b.dataset.templateAction==='retry-detail'&&templateSelector.last){void loadTemplateDetail(templateSelector.last.code,templateSelector.last.version);return;}
        if(b.dataset.templateFilter){templateSelector.filter=b.dataset.templateFilter;renderTemplateCards();return;}
        if(b.dataset.templateCode){void loadTemplateDetail(b.dataset.templateCode,Number(b.dataset.templateVersion));}
    });
}
