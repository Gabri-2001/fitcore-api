(function(root){
'use strict';
const cardio=typeof module==='object'&&module.exports?require('./plan-cardio.js'):root.FitCorePlanCardio;
function copy(circuits){return (circuits||[]).map(c=>({name:c.name,firstExerciseOrder:c.firstExerciseOrder,lastExerciseOrder:c.lastExerciseOrder,rounds:c.rounds,transitionRestSeconds:c.transitionRestSeconds,roundRestSeconds:c.roundRestSeconds,instructions:c.instructions??null}));}
function station(day,index){const order=cardio.ordered(day).findIndex(s=>s.kind==='exercise'&&s.index===index)+1;return (day.circuits||[]).find(c=>c.firstExerciseOrder<=order&&order<=c.lastExerciseOrder);}
function validate(day,c,index=-1,checkDose=true){
 if(day.dayType==='REST')return 'Un día de descanso no admite circuitos.';
 const first=c.firstExerciseOrder,last=c.lastExerciseOrder,steps=cardio.ordered(day);
 if(!c.name?.trim()||c.name.length>120||!Number.isInteger(first)||!Number.isInteger(last)||first<1||last<=first||last>steps.length)return 'Selecciona al menos dos estaciones consecutivas.';
 if(!Number.isInteger(c.rounds)||c.rounds<1||c.rounds>30||![c.transitionRestSeconds,c.roundRestSeconds].every(v=>Number.isInteger(v)&&v>=0&&v<=2147483647)||(c.instructions||'').length>1000)return 'Revisa rondas, descansos e instrucciones.';
 if((day.circuits||[]).some((other,i)=>i!==index&&first<=other.lastExerciseOrder&&last>=other.firstExerciseOrder))return 'Los circuitos no pueden solaparse.';
 const members=steps.slice(first-1,last);
 if(members.some(s=>s.kind!=='exercise'))return 'El circuito no puede contener cardio.';
 if(checkDose&&members.some(s=>s.value.sets!==1||s.value.restSeconds!==0))return 'Cada estación debe tener una serie y descanso propio del circuito.';
 return null;
}
function save(day,c,index=-1){
 const error=validate(day,c,index,false);if(error)throw Error(error);
 const members=cardio.ordered(day).slice(c.firstExerciseOrder-1,c.lastExerciseOrder);
 members.forEach(s=>{s.value.sets=1;s.value.restSeconds=0;});
 day.circuits=day.circuits||[];
 if(index<0)day.circuits.push({...c});else day.circuits[index]={...c};
}
function effective(day){return (day.exercises||[]).map((e,i)=>({...e,sets:station(day,i)?.rounds??e.sets}));}
function rest(c){return c.rounds*(c.lastExerciseOrder-c.firstExerciseOrder)*c.transitionRestSeconds+(c.rounds-1)*c.roundRestSeconds;}
function valid(day){return (day.circuits||[]).every((c,i)=>!validate(day,c,i));}
const api=Object.freeze({copy,station,validate,save,effective,rest,valid});
if(typeof module==='object'&&module.exports)module.exports=api;else root.FitCorePlanCircuits=api;
})(typeof globalThis!=='undefined'?globalThis:this);
