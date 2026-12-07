/** Session cardiovascular result helpers; pure functions are shared with Node regression tests. */
(function(root,factory){
    const api=factory();
    if(typeof module==='object'&&module.exports)module.exports=api;
    else root.FitCoreSessionCardio=api;
})(typeof globalThis!=='undefined'?globalThis:this,function(){
    'use strict';
    function summary(blocks){
        const completed=blocks.filter(b=>b.status==='COMPLETED');
        return {total:blocks.length,completed:completed.length,skipped:blocks.filter(b=>b.status==='SKIPPED').length,
            pending:blocks.filter(b=>b.status==='PENDING').length,
            seconds:completed.reduce((sum,b)=>sum+(b.actualElapsedSeconds??0),0),
            knownDistanceMeters:completed.filter(b=>b.actualDistanceMeters!=null).reduce((sum,b)=>sum+Number(b.actualDistanceMeters),0),
            distanceCount:completed.filter(b=>b.actualDistanceMeters!=null).length};
    }
    function nextOrder(exercises,blocks){
        return Math.max(0,exercises.length,...exercises.map(e=>Number(e.plannedExerciseOrder)||0),
            ...blocks.map(b=>Number(b.blockOrder)||0))+1;
    }
    function actualDistance(value,unit){
        if(String(value??'').trim()==='')return null;
        if(!['km','m'].includes(unit))throw Error('Unidad de distancia no válida.');
        const meters=Number(value)*(unit==='km'?1000:1);
        const rounded=Math.round(meters*100)/100;
        if(!Number.isFinite(meters)||meters<0||meters>9999999999.99||Math.abs(meters-rounded)>0.000002)
            throw Error('Introduce una distancia no negativa con precisión de hasta centímetros.');
        return rounded;
    }
    function duration(value){
        if(!/^\d{2}:\d{2}:\d{2}$/.test(String(value??'').trim()))return null;
        const [h,m,s]=value.trim().split(':').map(Number);
        return m<60&&s<60?h*3600+m*60+s:null;
    }
    function payload(fields){
        const elapsed=duration(fields.elapsed),moving=String(fields.moving??'').trim()===''?null:duration(fields.moving);
        if(!elapsed)throw Error('Introduce una duración realizada válida (HH:MM:SS).');
        if(String(fields.moving??'').trim()!==''&&(!moving||moving>elapsed))
            throw Error('El tiempo en movimiento debe ser positivo y no superar el tiempo total.');
        const heart=String(fields.heart??'').trim()===''?null:Number(fields.heart);
        if(heart!==null&&(!Number.isInteger(heart)||heart<20||heart>260))throw Error('Introduce pulsaciones entre 20 y 260.');
        const intensity=fields.intensity||null;
        if(intensity&&!['EASY','MODERATE','VIGOROUS'].includes(intensity))throw Error('Intensidad no válida.');
        const notes=String(fields.notes??'').trim()||null;
        if(notes&&notes.length>1500)throw Error('Las notas no pueden superar 1500 caracteres.');
        return {actualStartedAt:fields.startedAt??null,actualElapsedSeconds:elapsed,actualMovingSeconds:moving,
            actualDistanceMeters:actualDistance(fields.distance,fields.unit),averageHeartRate:heart,perceivedIntensity:intensity,notes};
    }
    return Object.freeze({summary,nextOrder,actualDistance,duration,payload});
});

// Browser integration. All measured data comes from the session API, not the plan draft.
let sessionCardioDraft=null;
function sessionCardioPath(id=state.currentSession?.id){
    return '/api/users/'+state.auth.userId+'/workout-sessions/'+id+'/cardio-blocks';
}
function sessionCardioMetric(label,value){
    return '<span><small>'+escapeHtml(label)+'</small><strong>'+escapeHtml(String(value))+'</strong></span>';
}
function sessionCardioDuration(seconds){
    return seconds==null?'Sin registrar':FitCorePlanCardio.durationLabel(seconds);
}
function sessionCardioDistance(meters){
    return meters==null?'Sin registrar':FitCorePlanCardio.distanceLabel(meters);
}
function sessionCardioCard(block,editable){
    const c=FitCorePlanCardio, done=block.status==='COMPLETED',skipped=block.status==='SKIPPED';
    const title=c.MODALITIES[block.modality]||'Cardio';
    const planned=sessionCardioMetric('Duración',c.durationLabel(block.durationMinSeconds,block.durationMaxSeconds))+
        sessionCardioMetric('Distancia',c.distanceLabel(block.targetDistanceMeters))+
        sessionCardioMetric('Intensidad',c.INTENSITIES[block.intensity]||'—');
    const pace=block.averagePaceSecondsPerKm;
    const paceLabel=pace==null?'Sin registrar':Math.floor(pace/60)+':'+String(pace%60).padStart(2,'0')+' min/km';
    const actual=done?'<div class="session-cardio-metrics">'+sessionCardioMetric('Duración',sessionCardioDuration(block.actualElapsedSeconds))+
        sessionCardioMetric('Distancia',sessionCardioDistance(block.actualDistanceMeters))+
        sessionCardioMetric('Velocidad',block.averageSpeedKmh==null?'Sin registrar':Number(block.averageSpeedKmh).toLocaleString('es-ES',{maximumFractionDigits:2})+' km/h')+
        sessionCardioMetric('Ritmo',paceLabel)+sessionCardioMetric('Pulsaciones',block.averageHeartRate==null?'Sin registrar':block.averageHeartRate+' ppm')+
        sessionCardioMetric('Intensidad',c.INTENSITIES[block.perceivedIntensity]||'Sin registrar')+'</div>'+
        (block.metricTimeBasis?'<small class="session-cardio-help">Métricas sobre '+(block.metricTimeBasis==='MOVING'?'tiempo en movimiento':'tiempo total')+'.</small>':'')+
        (block.notes?'<p class="session-cardio-note">'+escapeHtml(block.notes)+'</p>':''):
        '<p class="session-cardio-help">'+(skipped?'Actividad omitida. No contabiliza como realizada.':'Todavía no has registrado resultados.')+'</p>';
    return '<article class="session-cardio-card" data-session-cardio-id="'+Number(block.id)+'"><header><span class="plan-cardio-icon">'+planDayIcon('CARDIO')+'</span><div><h4>'+escapeHtml(title)+'</h4><small>'+escapeHtml(c.PHASES[block.phase]||'')+' · Paso '+Number(block.blockOrder)+'</small></div><span class="status-pill" data-state="'+(done?'COMPLETED':'')+'">'+(done?'Realizada':skipped?'Omitida':'Pendiente')+'</span></header>'+
        '<div class="session-cardio-target"><h5>Objetivo planificado</h5><div class="session-cardio-metrics">'+planned+'</div>'+(block.instructions?'<p class="session-cardio-note">'+escapeHtml(block.instructions)+'</p>':'')+'</div>'+
        '<div class="session-cardio-actual"><h5>Resultados reales</h5>'+actual+'</div>'+
        (editable?'<footer>'+(done||skipped?'':'<button type="button" class="text-button" data-session-cardio-skip>Omitir</button>')+
            '<button type="button" class="button '+(done?'button-secondary':'button-primary')+'" data-session-cardio-edit>'+(done?'Editar resultado':'Registrar resultado')+'</button></footer>':'')+'</article>';
}
function renderSessionCardio(){
    const section=$('session-cardio-section');
    if(!section)return;
    const active=state.currentSession?.status==='IN_PROGRESS',exists=!!state.currentSession;
    const ready=state.sessionCardioReady,loading=state.sessionLoading,busy=state.sessionCardioBusy||state.sessionCircuitBusy||state.sessionFinishing;
    const blocks=state.sessionCardio;
    const pure=exists&&!state.sessionExercises.length&&(blocks.length>0||state.currentSession?.trainingDayType==='CARDIO');
    const show=exists&&((active&&!ready)||blocks.length>0||(active&&pure));
    section.hidden=!show;
    $('session-add-cardio').hidden=!active||state.currentSession?.workoutDayId!=null;
    $('session-add-cardio').disabled=!ready||loading||busy;
    $('session-refresh').disabled=loading||busy;
    $('open-exercise-picker').disabled=!active||!ready||loading||busy;
    $('session-complete').disabled=!active||!ready||loading||busy||FitCoreSessionCardio.summary(blocks).pending>0||state.sessionCircuits.some(c=>!c.resolved);
    $('view-training').classList.toggle('session-cardio-only',pure&&ready);
    $('session-exercises').hidden=pure&&ready;
    const summary=FitCoreSessionCardio.summary(blocks);
    $('session-cardio-summary').textContent=ready?(summary.completed+'/'+summary.total+' realizadas'+(summary.skipped?' · '+summary.skipped+' omitidas':'')+(summary.seconds?' · '+sessionCardioDuration(summary.seconds):'')):'';
    $('session-cardio-list').innerHTML=!show?'':!ready?(loading?'<p class="session-cardio-help">Cargando actividades…</p>':'<p role="alert">No se han podido cargar todas las actividades. Recarga la sesión antes de continuar.</p>'):
        blocks.length?[...blocks].sort((a,b)=>a.blockOrder-b.blockOrder).map(b=>sessionCardioCard(b,active&&!busy)).join(''):
        '<p class="session-cardio-help">Añade una actividad cardiovascular para empezar.</p>';
}
function openSessionCardioResult(block){
    if(!state.sessionCardioReady||state.sessionCardioBusy||state.sessionCircuitBusy||state.currentSession?.status!=='IN_PROGRESS')return;
    sessionCardioDraft={sessionId:state.currentSession.id,id:block.id,startedAt:block.actualStartedAt??null};
    $('session-cardio-result-title').textContent=FitCorePlanCardio.MODALITIES[block.modality]||'Registrar cardio';
    $('session-cardio-result-target').textContent='Objetivo: '+FitCorePlanCardio.durationLabel(block.durationMinSeconds,block.durationMaxSeconds)+' · '+FitCorePlanCardio.INTENSITIES[block.intensity];
    const format=v=>v==null?'':FitCoreDurationInput.format(v)||'';
    $('session-cardio-elapsed').value=format(block.actualElapsedSeconds);
    $('session-cardio-elapsed').setCustomValidity('');
    $('session-cardio-moving').value=format(block.actualMovingSeconds);
    const distance=block.actualDistanceMeters,unit=distance!=null&&distance<1000?'m':'km';
    $('session-cardio-unit').value=unit;
    $('session-cardio-distance').value=distance==null?'':String(FitCorePlanCardio.distanceFromMeters(Number(distance),unit));
    $('session-cardio-unit').dataset.previous=unit;
    $('session-cardio-heart').value=block.averageHeartRate??'';
    $('session-cardio-intensity').value=block.perceivedIntensity??'';
    $('session-cardio-notes').value=block.notes??'';
    $('session-cardio-result-error').textContent='';
    $('session-cardio-result-dialog').showModal();
}
async function mutateSessionCardio(draft,suffix,payload){
    if(state.sessionCardioBusy||state.sessionCircuitBusy||!state.sessionCardioReady||state.currentSession?.id!==draft.sessionId)return false;
    state.sessionCardioBusy=true;renderSessionCardio();
    try{
        const result=await api(sessionCardioPath(draft.sessionId)+'/'+draft.id+'/'+suffix,{method:'PUT',...(payload?{body:JSON.stringify(payload)}:{})});
        if(state.currentSession?.id!==draft.sessionId)return false;
        state.sessionCardio=state.sessionCardio.map(b=>b.id===result.id?result:b);
        toast(suffix==='skip'?'Actividad omitida.':'Resultado cardiovascular guardado.');
        return true;
    }finally{state.sessionCardioBusy=false;renderSessionCardio();}
}
function bindSessionCardio(){
    const dialog=$('session-cardio-result-dialog'),form=$('session-cardio-result-form');
    $('session-add-cardio').addEventListener('click',()=>{
        if(!state.sessionCardioReady||state.sessionCardioBusy||state.sessionCircuitBusy||state.currentSession?.status!=='IN_PROGRESS'||state.currentSession.workoutDayId!=null)return;
        planCardioDraft={free:true,sessionId:state.currentSession.id};
        populateCardioPrescriptionDialog(null,true);
    });
    $('session-cardio-list').addEventListener('click',async event=>{
        const row=event.target.closest('[data-session-cardio-id]');
        if(!row)return;
        const block=state.sessionCardio.find(b=>b.id===Number(row.dataset.sessionCardioId));
        if(!block)return;
        if(event.target.closest('[data-session-cardio-edit]'))openSessionCardioResult(block);
        if(event.target.closest('[data-session-cardio-skip]')){
            const draft={sessionId:state.currentSession.id,id:block.id};
            if(!await confirmAction('Omitir actividad','No se registrará ningún resultado de esta actividad.'))return;
            try{await mutateSessionCardio(draft,'skip');}catch(error){toast(error.message,true);}
        }
    });
    $('session-cardio-wheel').addEventListener('click',()=>{
        const input=$('session-cardio-elapsed');
        openRestWheelEditor({mode:'session-cardio',seconds:FitCoreDurationInput.parse(input.value)||1,input,exerciseName:$('session-cardio-result-title').textContent,durationTitle:'Duración realizada'});
    });
    $('session-cardio-unit').addEventListener('change',()=>{
        const select=$('session-cardio-unit'),input=$('session-cardio-distance');
        try{const meters=FitCoreSessionCardio.actualDistance(input.value,select.dataset.previous);
            input.value=meters==null?'':String(FitCorePlanCardio.distanceFromMeters(meters,select.value));
            select.dataset.previous=select.value;
        }catch(error){select.value=select.dataset.previous;$('session-cardio-result-error').textContent=error.message;}
    });
    dialog.querySelectorAll('[data-close-session-cardio]').forEach(button=>button.addEventListener('click',()=>{if(!state.sessionCardioBusy)dialog.close();}));
    dialog.addEventListener('cancel',e=>{if(state.sessionCardioBusy)e.preventDefault();});
    dialog.addEventListener('close',()=>{sessionCardioDraft=null;});
    form.addEventListener('submit',async event=>{
        event.preventDefault();
        if(!sessionCardioDraft||state.sessionCardioBusy)return;
        const draft=sessionCardioDraft,submit=form.querySelector('[type=submit]');
        try{
            const payload=FitCoreSessionCardio.payload({elapsed:$('session-cardio-elapsed').value,moving:$('session-cardio-moving').value,
                distance:$('session-cardio-distance').value,unit:$('session-cardio-unit').value,heart:$('session-cardio-heart').value,
                intensity:$('session-cardio-intensity').value,notes:$('session-cardio-notes').value,startedAt:draft.startedAt});
            submit.disabled=true;
            if(await mutateSessionCardio(draft,'result',payload))dialog.close();
        }catch(error){$('session-cardio-result-error').textContent=error.message;}
        finally{submit.disabled=false;}
    });
}
