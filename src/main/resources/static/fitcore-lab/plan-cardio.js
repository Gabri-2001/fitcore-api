/** Shared ordered plan activities; cardio never masquerades as an exercise. */
(function(root){
    'use strict';
    const MODALITIES=Object.freeze({WALK:'Caminar',RUN:'Correr',TRAIL_RUN:'Carrera de montaña',
        TREADMILL_WALK:'Caminar en cinta',TREADMILL_RUN:'Correr en cinta',BIKE:'Ciclismo',STATIONARY_BIKE:'Bicicleta estática'});
    const PHASES=Object.freeze({WARM_UP:'Calentamiento',MAIN:'Actividad principal',COOL_DOWN:'Vuelta a la calma'});
    const INTENSITIES=Object.freeze({EASY:'Suave',MODERATE:'Moderada',VIGOROUS:'Alta'});
    const positive=v=>Number.isSafeInteger(v)&&v>0;
    function valid(b){
        return !!b&&Object.hasOwn(MODALITIES,b.modality)&&Object.hasOwn(PHASES,b.phase)&&
            Object.hasOwn(INTENSITIES,b.intensity)&&positive(b.durationMinSeconds)&&
            positive(b.durationMaxSeconds)&&b.durationMaxSeconds>=b.durationMinSeconds&&
            b.durationMaxSeconds<=359999&&
            (b.targetDistanceMeters==null||(typeof b.targetDistanceMeters==='number'&&
                Number.isFinite(b.targetDistanceMeters)&&b.targetDistanceMeters>=0.01&&
                b.targetDistanceMeters<=9999999999.99&&
                Math.abs(b.targetDistanceMeters*100-Math.round(b.targetDistanceMeters*100))<0.0002))&&
            (b.instructions==null||(typeof b.instructions==='string'&&b.instructions.length<=1000));
    }
    function copyBlocks(blocks=[]){
        return (blocks||[]).map(b=>({blockOrder:b.blockOrder,modality:b.modality,phase:b.phase,
            intensity:b.intensity,durationMinSeconds:b.durationMinSeconds,durationMaxSeconds:b.durationMaxSeconds,
            targetDistanceMeters:b.targetDistanceMeters??null,instructions:b.instructions??null}));
    }
    // The exercise array retains its relative order; cardio blockOrder stores its absolute slot.
    function ordered(day){
        const steps=(day.exercises||[]).map((value,index)=>({kind:'exercise',value,index}));
        const blocks=(day.cardioBlocks||[]).map((value,index)=>({kind:'cardio',value,index}))
            .sort((a,b)=>a.value.blockOrder-b.value.blockOrder);
        for(const block of blocks){
            const position=positive(block.value.blockOrder)?block.value.blockOrder-1:steps.length;
            steps.splice(Math.min(position,steps.length),0,block);
        }
        return steps;
    }
    function apply(day,steps){
        const old=ordered(day),changes=[];
        for(const circuit of day.circuits||[]){
            const members=old.slice(circuit.firstExerciseOrder-1,circuit.lastExerciseOrder).map(s=>s.value);
            const positions=steps.map((s,i)=>members.includes(s.value)?i+1:0).filter(Boolean);
            if(positions.length<2||positions.at(-1)-positions[0]+1!==positions.length)return false;
            changes.push([circuit,positions[0],positions.at(-1)]);
        }
        changes.forEach(([c,first,last])=>{c.firstExerciseOrder=first;c.lastExerciseOrder=last;});
        day.exercises=steps.filter(s=>s.kind==='exercise').map(s=>s.value);
        day.cardioBlocks=steps.flatMap((s,i)=>{
            if(s.kind!=='cardio')return [];
            s.value.blockOrder=i+1;
            return [s.value];
        });
        return true;
    }
    function append(day,kind,value){return apply(day,[...ordered(day),{kind,value}]);}
    function remove(day,kind,index){
        const steps=ordered(day);
        return apply(day,steps.filter(s=>!(s.kind===kind&&s.index===index)));
    }
    function move(day,kind,index,delta){
        const steps=ordered(day),from=steps.findIndex(s=>s.kind===kind&&s.index===index);
        const to=from+delta;
        if(from<0||to<0||to>=steps.length)return false;
        const [step]=steps.splice(from,1);steps.splice(to,0,step);return apply(day,steps);
    }
    function reorder(day,indices){
        const steps=ordered(day);
        if(indices.length!==steps.length||new Set(indices).size!==steps.length||
           indices.some(i=>!Number.isInteger(i)||i<0||i>=steps.length))return false;
        return apply(day,indices.map(i=>steps[i]));
    }
    function serialize(day,exercisePayload){
        const exercises=[],cardioBlocks=[];
        ordered(day).forEach((s,i)=>{
            if(s.kind==='exercise')exercises.push({...exercisePayload(s.value),exerciseOrder:i+1});
            else cardioBlocks.push({...copyBlocks([s.value])[0],blockOrder:i+1});
        });
        return {exercises,cardioBlocks};
    }
    function classification(base,day){
        const blocks=day.cardioBlocks||[];
        if(!blocks.length)return base;
        if(blocks.some(b=>!valid(b)))return {...base,provisional:true,confidence:'low',reasons:[...base.reasons,'Revisa los objetivos de cardio']};
        if(!(day.exercises||[]).length)
            return {...base,structure:'CARDIO',focus:[],coverage:1,confidence:'high',provisional:false,reasons:[]};
        // Supplementary cardio does not determine the exercise day type.
        return base;
    }
    // Reuse the rest wheel interaction with practical cardio increments.
    // Preserve exact saved values and allow manual entry up to 99:59:59.
    function durationOptions(saved,minimum=1){
        const lower=positive(minimum)&&minimum<=359999?minimum:1;
        const values=new Set([lower]);
        for(let v=5;v<=120;v+=5)if(v>=lower)values.add(v);
        for(let v=135;v<=300;v+=15)if(v>=lower)values.add(v);
        for(let v=360;v<=7200;v+=60)if(v>=lower)values.add(v);
        // Long-duration goals are unusual but must remain editable without rounding.
        for(let v=7500;v<=359999;v+=300)if(v>=lower)values.add(v);
        if(positive(saved)&&saved>=lower&&saved<=359999)values.add(saved);
        return [...values].sort((a,b)=>a-b);
    }
    function reorderSection(day,kind,indices){
        const steps=ordered(day),slots=steps.map((s,i)=>s.kind===kind?i:-1).filter(i=>i>=0);
        if(!['exercise','cardio'].includes(kind)||indices.length!==slots.length||new Set(indices).size!==slots.length||
            indices.some(i=>!Number.isInteger(i)||i<0||i>=slots.length))return false;
        const order=steps.map((_,i)=>i);
        slots.forEach((slot,i)=>order[slot]=slots[indices[i]]);
        return reorder(day,order);
    }
    function moveSection(day,kind,index,delta){
        const steps=ordered(day).filter(s=>s.kind===kind);
        const from=steps.findIndex(s=>s.index===index),to=from+delta;
        if(from<0||to<0||to>=steps.length)return false;
        const order=steps.map((_,i)=>i);
        const [item]=order.splice(from,1);order.splice(to,0,item);
        return reorderSection(day,kind,order);
    }
    function placeCardio(day,block,position){
        const steps=ordered(day),index=steps.findIndex(s=>s.kind==='cardio'&&s.value===block);
        if(index<0||!Number.isInteger(position)||position<1||position>steps.length)return false;
        const [item]=steps.splice(index,1);steps.splice(position-1,0,item);return apply(day,steps);
    }
    function distanceToMeters(value,unit){
        if(!['km','m'].includes(unit)||String(value).trim()==='')return null;
        const meters=Number(value)*(unit==='km'?1000:1);
        if(!Number.isFinite(meters)||meters<0.01||meters>9999999999.99)return null;
        const rounded=Math.round(meters*100)/100;
        return Math.abs(meters-rounded)<0.000002?rounded:null;
    }
    function distanceFromMeters(meters,unit){
        return unit==='km'?Number((meters/1000).toFixed(5)):Number(meters.toFixed(2));
    }
    function distanceLabel(meters){
        if(meters==null)return 'Sin objetivo';
        const unit=meters>=1000?'km':'m';
        return distanceFromMeters(meters,unit).toLocaleString('es-ES',{maximumFractionDigits:unit==='km'?5:2})+' '+unit;
    }
    // Compact display only: never round or change the stored second values.
    function durationLabel(min,max=min){
        if(!positive(min)||!positive(max)||max<min)return '—';
        const format=n=>{
            const h=Math.floor(n/3600),m=Math.floor(n%3600/60),s=n%60;
            return [h?h+' h':'',m?m+' min':'',s?s+' s':''].filter(Boolean).join(' ');
        };
        if(min===max)return format(min);
        if(max<60)return min+'–'+max+' s';
        if(max<3600&&min%60===0&&max%60===0)return min/60+'–'+max/60+' min';
        if(min%3600===0&&max%3600===0)return min/3600+'–'+max/3600+' h';
        return format(min)+' – '+format(max);
    }
    // Visibility is derived from the selected day, never a global panel toggle.
    // A manually selected CARDIO day starts with the cardio section even when empty.
    // Automatically classified days with only cardio activities use the same layout.
    // Populated sections always remain visible, regardless of classification.
    function sectionsForDay(day){
        const hasExercises=!!day?.exercises?.length,hasCardio=!!day?.cardioBlocks?.length;
        const cardioDay=day?.dayTypeManual===false
            ? !hasExercises&&hasCardio
            : day?.dayType==='CARDIO';
        const exercise=!cardioDay||hasExercises;
        const cardio=cardioDay||hasCardio;
        return {exercise,cardio,cardioOnly:cardio&&!exercise};
    }
    const api=Object.freeze({MODALITIES,PHASES,INTENSITIES,valid,copyBlocks,ordered,apply,append,remove,move,reorder,serialize,classification,durationOptions,reorderSection,moveSection,placeCardio,distanceToMeters,distanceFromMeters,distanceLabel,durationLabel,sectionsForDay});
    if(typeof module!=='undefined'&&module.exports)module.exports=api;
    root.FitCorePlanCardio=api;
})(typeof globalThis!=='undefined'?globalThis:this);
