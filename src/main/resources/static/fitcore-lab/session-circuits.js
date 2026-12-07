(function(root){
'use strict';
function counts(c){return {performed:c.performed,skipped:c.skipped,pending:c.total-c.performed-c.skipped};}
function rest(c,now=Date.now()){
 if(c.resolved||!c.next)return null;
 const index=c.sequence.findIndex(s=>s.round===c.next.round&&s.station===c.next.station);
 const last=c.sequence[index-1];
 if(!last||last.status!=='COMPLETED'||!last.resolvedAt||last.restAfterSeconds<=0)return null;
 const until=Date.parse(last.resolvedAt)+last.restAfterSeconds*1000;
 if(!Number.isFinite(until)||until<=now)return null;
 return {key:last.round+':'+last.station+':'+last.resolvedAt,remaining:Math.ceil((until-now)/1000),total:last.restAfterSeconds,
    kind:last.round===c.next.round?'station':'round'};
}
function mergeSets(map,c){for(const e of c.stations)map.set(e.id,c.sequence.filter(s=>s.sessionExerciseId===e.id).map(s=>s.result).sort((a,b)=>a.setNumber-b.setNumber));}
function validate(payload,timed){
 if(timed?!(payload.durationSeconds>0):!(payload.reps>0))throw Error(timed?'Introduce una duración positiva.':'Introduce repeticiones positivas.');
 if(payload.rpe!=null&&(!Number.isFinite(payload.rpe)||payload.rpe<0||payload.rpe>10))throw Error('RPE debe estar entre 0 y 10.');
 return payload;
}
const api=Object.freeze({counts,rest,mergeSets,validate});
if(typeof module==='object'&&module.exports)module.exports=api;else root.FitCoreSessionCircuits=api;
})(typeof globalThis!=='undefined'?globalThis:this);

let executionCircuitDraft=null;
const executionRounds=new Map();
function circuitIdentity(c){return state.auth?.userId+':'+state.currentSession?.id+':'+c.id;}
function circuitRestKey(c,r){return 'fitcore.circuit.rest:'+circuitIdentity(c)+':'+r.key;}
function circuitRest(c){
 const r=FitCoreSessionCircuits.rest(c);
 if(!r)return null;
 try{if(localStorage.getItem(circuitRestKey(c,r)))return null;}catch(_){}
 return r;
}
function circuitExercise(c,s){return c.stations.find(e=>e.id===s.sessionExerciseId);}
function circuitExerciseLabel(e){return variantName(e.exerciseVariantCode);}
function circuitTarget(e){
 const timed=exerciseDefaultUnit(e.exerciseVariantCode)==='SECONDS';
 return FitCorePlanTargets.label({reps:e.plannedReps,repsMax:e.plannedRepsMax,targetDurationSeconds:e.plannedDurationSeconds,
    targetDurationMaxSeconds:e.plannedDurationMaxSeconds,targetRirMin:e.plannedRirMin,targetRirMax:e.plannedRirMax,countingMode:e.countingMode},timed,FitCoreDurationInput.format)||'Sin objetivo cuantificado';
}
function renderSessionCircuits(){
 const container=$('session-circuits');if(!container)return;
 const active=state.currentSession?.status==='IN_PROGRESS',ready=state.sessionCardioReady;
 const busy=state.sessionCircuitBusy||state.sessionCardioBusy||state.sessionLoading||state.sessionFinishing;
 container.hidden=!state.currentSession||!ready||!state.sessionCircuits.length;
 if(container.hidden){container.innerHTML='';return;}
 container.innerHTML=state.sessionCircuits.map(c=>{
    const n=FitCoreSessionCircuits.counts(c),current=c.next,identity=circuitIdentity(c);
    const round=executionRounds.get(identity)||current?.round||c.rounds;
    const steps=c.sequence.filter(s=>s.round===round);
    return '<article class="session-circuit-card" data-execution-circuit="'+c.id+'"><header><div class="plan-circuit-mark">↻</div><div><h3>'+escapeHtml(c.name)+'</h3><small>Paso '+c.firstExerciseOrder+'–'+c.lastExerciseOrder+' · '+c.rounds+' rondas · '+c.stations.length+' estaciones</small></div><span class="status-pill" data-state="'+(c.resolved?'COMPLETED':'')+'">'+(c.resolved?'Resuelto':'En curso')+'</span></header>'+
      '<div class="session-circuit-progress" role="progressbar" aria-label="Estaciones resueltas" aria-valuenow="'+(n.performed+n.skipped)+'" aria-valuemax="'+c.total+'" aria-valuemin="0"><i style="width:'+n.performed/c.total*100+'%"></i><b style="width:'+n.skipped/c.total*100+'%"></b></div>'+
      '<div class="session-circuit-counts"><span>'+n.performed+' realizadas</span><span>'+n.skipped+' omitidas</span><span>'+n.pending+' pendientes</span></div>'+
      (c.instructions?'<p class="session-circuit-note">'+escapeHtml(c.instructions)+'</p>':'')+
      (current?'<div class="session-circuit-current"><p class="eyebrow">ESTACIÓN ACTUAL · RONDA '+current.round+'/'+c.rounds+' · '+current.station+'/'+c.stations.length+'</p><h4>'+escapeHtml(circuitExerciseLabel(circuitExercise(c,current)))+'</h4><p>'+escapeHtml(circuitTarget(circuitExercise(c,current)))+'</p>'+plannedCueMarkup(circuitExercise(c,current).plannedExecutionInstructions,circuitExercise(c,current).plannedRequirementNotes)+
      (active&&!busy?'<div class="button-row"><button type="button" class="button button-primary" data-circuit-edit="'+current.round+':'+current.station+'">Registrar resultado</button><button type="button" class="button button-secondary" data-circuit-skip="'+current.round+':'+current.station+'">Omitir estación</button></div>':'')+'</div>':'')+
      '<div class="session-circuit-rest" data-circuit-rest hidden><span data-circuit-rest-kind></span><strong data-circuit-rest-value></strong><button type="button" class="text-button" data-circuit-dismiss>Finalizar descanso</button></div>'+
      '<div class="session-circuit-round"><label>Consultar ronda <select data-circuit-round>'+Array.from({length:c.rounds},(_,i)=>'<option value="'+(i+1)+'" '+(round===i+1?'selected':'')+'>Ronda '+(i+1)+'</option>').join('')+'</select></label></div>'+
      '<div class="session-circuit-stations">'+steps.map(s=>{
        const e=circuitExercise(c,s),actual=s.result;
        const description=s.status==='COMPLETED'?(actual.durationSeconds!=null?formatDuration(actual.durationSeconds):actual.reps+' reps')+(actual.weight!=null?' · '+actual.weight+' kg':'')+(actual.addedWeightKg!=null?' · +'+actual.addedWeightKg+' kg':'')+(actual.assistanceWeightKg!=null?' · asistencia '+actual.assistanceWeightKg+' kg':'')+(actual.rir!=null?' · RIR '+actual.rir:'')+(actual.rpe!=null?' · RPE '+actual.rpe:''):s.status==='SKIPPED'?'Omitida':circuitTarget(e);
        return '<div class="session-circuit-station"><span class="session-circuit-station-number">'+s.station+'</span><div><strong>'+escapeHtml(circuitExerciseLabel(e))+'</strong><small>'+escapeHtml(description)+'</small></div><span class="session-circuit-step-status">'+(s.status==='COMPLETED'?'Realizada':s.status==='SKIPPED'?'Omitida':'Pendiente')+'</span>'+
          (active&&!busy&&s.status==='COMPLETED'?'<button type="button" class="text-button" data-circuit-edit="'+s.round+':'+s.station+'">Editar</button>':'')+'</div>';
      }).join('')+'</div>'+
      (active&&!busy&&!c.resolved?'<footer><button type="button" class="text-button danger" data-circuit-skip-rest>Omitir estaciones restantes</button></footer>':'')+'</article>';
 }).join('');
 tickCircuitRests();
}
function tickCircuitRests(){
 const active=state.currentSession?.status==='IN_PROGRESS'&&state.sessionCardioReady;
 document.querySelectorAll('[data-execution-circuit]').forEach(card=>{
    const c=state.sessionCircuits.find(c=>c.id===Number(card.dataset.executionCircuit));
    const r=active&&c?circuitRest(c):null, panel=card.querySelector('[data-circuit-rest]');
    panel.hidden=!r;
    if(r){panel.querySelector('[data-circuit-rest-kind]').textContent=r.kind==='round'?'Descanso entre rondas':'Descanso entre estaciones';
        panel.querySelector('[data-circuit-rest-value]').textContent=formatDuration(r.remaining);}
 });
}
function openCircuitResult(c,s){
 if(state.sessionCircuitBusy||state.sessionCardioBusy||state.sessionLoading||state.sessionFinishing)return;
 const e=circuitExercise(c,s),v=state.variants.find(v=>v.code===e.exerciseVariantCode),base=state.exercises.find(x=>x.code===v?.exerciseCode);
 if(!v||!base)return toast('No se pudo cargar la configuración del ejercicio. Recarga la sesión.',true);
 const timed=base.defaultUnit==='SECONDS',r=s.result;
 executionCircuitDraft={userId:state.auth.userId,sessionId:state.currentSession.id,circuitId:c.id,round:s.round,station:s.station,timed};
 $('session-circuit-title').textContent=circuitExerciseLabel(e)+' · Ronda '+s.round;
 $('session-circuit-target').textContent='Objetivo: '+circuitTarget(e)+(e.countingMode==='PER_SIDE'?' · Introduce el valor de un lado tras realizar ambos.':'')+(e.plannedExecutionInstructions?' · '+e.plannedExecutionInstructions:'')+(e.plannedRequirementNotes?' · Material y apoyo: '+e.plannedRequirementNotes:'');
 const field=(label,attr,value,step='1',max='')=>'<label>'+label+'<input '+attr+' type="number" min="0" step="'+step+'" '+max+' value="'+(value??'')+'" placeholder="Sin registrar"></label>';
 $('session-circuit-fields').innerHTML='<input data-set-number type="hidden" value="'+s.round+'">'+
 (v.resistanceSource==='BODYWEIGHT'?'<label>Carga</label>'+sessionBodyweightLoadCell(v,r,s.round):field('Peso (kg)','data-set-weight',r.weight,'0.01'))+
 (timed?field('Duración realizada (segundos)','data-set-duration',r.durationSeconds):field('Repeticiones realizadas','data-set-reps',r.reps))+
 (base.code==='farmerCarry'?field('Distancia (m)','data-set-distance',r.distanceMeters,'0.01'):'')+
 (timed?'':field('RIR (opcional)','data-set-rir',r.rir,'1','max="10"'))+
 field('RPE (opcional)','data-set-rpe',r.rpe,'0.1','max="10"')+
 '<label class="session-circuit-notes">Notas (opcional)<textarea id="session-circuit-notes" maxlength="500" rows="2"></textarea></label>';
 $('session-circuit-notes').value=r.notes||'';
 $('session-circuit-error').textContent='';
 $('session-circuit-dialog').showModal();
}
async function mutateCircuit(circuitId,suffix,payload){
 if(!state.sessionCardioReady||state.sessionCircuitBusy||state.sessionCardioBusy||state.sessionLoading||state.sessionFinishing||state.currentSession?.status!=='IN_PROGRESS')return false;
 const uid=state.auth.userId,sid=state.currentSession.id;
 state.sessionCircuitBusy=true;renderSessionCardio();renderSessionCircuits();
 try{
    const c=await api('/api/users/'+uid+'/workout-sessions/'+sid+'/circuits/'+circuitId+'/'+suffix,{method:'PUT',...(payload?{body:JSON.stringify(payload)}:{})});
    if(state.currentSession?.id!==sid||state.auth?.userId!==uid)return false;
    state.sessionCircuits=state.sessionCircuits.map(x=>x.id===c.id?c:x);
    FitCoreSessionCircuits.mergeSets(state.sessionSets,c);
    state.sessionExercises=state.sessionExercises.map(e=>c.stations.find(s=>s.id===e.id)||e);
    executionRounds.delete(circuitIdentity(c));
    renderSessionSummary();void renderSessionMiniMap();
    return true;
 }catch(error){toast(error.message,true);return false;}
 finally{state.sessionCircuitBusy=false;renderSessionCardio();renderSessionCircuits();}
}
function bindSessionCircuits(){
 const container=$('session-circuits'),dialog=$('session-circuit-dialog'),form=$('session-circuit-form');
 setInterval(tickCircuitRests,1000);
 container.addEventListener('change',event=>{
    if(!event.target.matches('[data-circuit-round]'))return;
    const c=state.sessionCircuits.find(c=>c.id===Number(event.target.closest('[data-execution-circuit]').dataset.executionCircuit));
    if(c){executionRounds.set(circuitIdentity(c),Number(event.target.value));renderSessionCircuits();}
 });
 container.addEventListener('click',async event=>{
    const button=event.target.closest('button'),card=button?.closest('[data-execution-circuit]');
    if(!card)return;
    const c=state.sessionCircuits.find(c=>c.id===Number(card.dataset.executionCircuit));if(!c)return;
    if(button.hasAttribute('data-circuit-dismiss')){const r=circuitRest(c);if(r){try{localStorage.setItem(circuitRestKey(c,r),'1');}catch(_){}tickCircuitRests();}return;}
    const action=button.dataset.circuitEdit||button.dataset.circuitSkip;
    if(action){const [round,station]=action.split(':').map(Number),s=c.sequence.find(s=>s.round===round&&s.station===station);if(!s)return;
        if(button.hasAttribute('data-circuit-edit'))return openCircuitResult(c,s);
        if(await confirmAction('Omitir estación','No se registrará ninguna serie realizada.'))await mutateCircuit(c.id,'rounds/'+round+'/stations/'+station+'/skip');
    }else if(button.hasAttribute('data-circuit-skip-rest')&&await confirmAction('Omitir estaciones restantes','Se conservarán los resultados realizados. Las estaciones pendientes quedarán omitidas.'))await mutateCircuit(c.id,'skip-remaining');
 });
 dialog.querySelectorAll('[data-close-session-circuit]').forEach(b=>b.addEventListener('click',()=>{if(!state.sessionCircuitBusy)dialog.close();}));
 dialog.addEventListener('cancel',e=>{if(state.sessionCircuitBusy)e.preventDefault();});
 dialog.addEventListener('close',()=>{executionCircuitDraft=null;});
 form.addEventListener('change',event=>{
    if(event.target.matches('[data-set-load-mode]')){
       const input=form.querySelector('[data-set-extra-weight]');if(input){input.hidden=!['WEIGHTED','ASSISTED'].includes(event.target.value);if(input.hidden)input.value='';}
    }
 });
 form.addEventListener('submit',async event=>{
    event.preventDefault();const d=executionCircuitDraft;
    if(!d||state.sessionCircuitBusy||d.sessionId!==state.currentSession?.id||d.userId!==state.auth?.userId)return;
    try{
       const p=setBody(form);delete p.completed;delete p.setNumber;
       p.notes=$('session-circuit-notes').value.trim()||null;
       FitCoreSessionCircuits.validate(p,d.timed);
       const button=form.querySelector('[type=submit]');button.disabled=true;
       try{if(await mutateCircuit(d.circuitId,'rounds/'+d.round+'/stations/'+d.station+'/result',p))dialog.close();}
       finally{button.disabled=false;}
    }catch(error){$('session-circuit-error').textContent=error.message;}
 });
}
