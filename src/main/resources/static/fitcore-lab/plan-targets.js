/** Optional saved-plan target maxima and planned effort. Actual logs are independent. */
(function(root){
    'use strict';
    function extensions(e){
        return {repsMax:e.repsMax!=null&&e.repsMax===e.reps&&e.targetDurationSeconds==null?null:e.repsMax??null,
            targetDurationMaxSeconds:e.targetDurationMaxSeconds!=null&&e.targetDurationMaxSeconds===e.targetDurationSeconds&&e.reps==null?null:e.targetDurationMaxSeconds??null,
            targetRirMin:e.targetRirMin??null,targetRirMax:e.targetRirMax??null,countingMode:e.countingMode??'TOTAL'};
    }
    const supportsPerSide=variant=>['UNILATERAL','ALTERNATING','ISO_LATERAL'].includes(variant?.laterality);
    const multiplier=e=>e?.countingMode==='PER_SIDE'?2:1;
    function normalizeVariant(e,variant){
        if(!supportsPerSide(variant)||e.targetDistanceMeters!=null)e.countingMode='TOTAL';
    }
    const positive=v=>Number.isSafeInteger(v)&&v>0;
    function valid(e,timed){
        const x={...extensions(e),repsMax:e.repsMax??null,targetDurationMaxSeconds:e.targetDurationMaxSeconds??null};
        const low=timed?e.targetDurationSeconds:e.reps;
        if(!['TOTAL','PER_SIDE'].includes(x.countingMode)||(x.countingMode==='PER_SIDE'&&e.targetDistanceMeters!=null))return false;
        if(!positive(low)|| (timed&&low>359999))return false;
        if(timed){
            if(x.repsMax!==null||x.targetRirMin!==null||x.targetRirMax!==null)return false;
            return x.targetDurationMaxSeconds===null ||
                (positive(x.targetDurationMaxSeconds)&&x.targetDurationMaxSeconds>=low&&x.targetDurationMaxSeconds<=359999);
        }
        if(x.targetDurationMaxSeconds!==null)return false;
        if(x.repsMax!==null&&(!positive(x.repsMax)||x.repsMax<low))return false;
        return (x.targetRirMin===null&&x.targetRirMax===null)||
            (Number.isInteger(x.targetRirMin)&&Number.isInteger(x.targetRirMax)&&
            x.targetRirMin>=0&&x.targetRirMax<=10&&x.targetRirMax>=x.targetRirMin);
    }
    function label(e,timed,formatTime){
        const x=extensions(e);
        const low=timed?e.targetDurationSeconds:e.reps;
        const high=timed?x.targetDurationMaxSeconds:x.repsMax;
        if(!positive(low))return '';
        if(!valid(e,timed))return 'Revisar objetivos';
        if(high===null&&x.targetRirMin===null&&x.countingMode!=='PER_SIDE')return '';
        const format=timed?formatTime:String;
        const range=format(low)+(high!==null&&high!==low?'–'+format(high):'');
        const effort=x.targetRirMin===null?'':' · RIR '+x.targetRirMin+
            (x.targetRirMin!==x.targetRirMax?'–'+x.targetRirMax:'');
        return range+(timed?'':' reps')+(x.countingMode==='PER_SIDE'?' por lado':'')+effort;
    }
    function switchUnit(e,wasTimed,isTimed){
        if(wasTimed===isTimed)return;
        Object.assign(e,{reps:isTimed?null:10,targetDurationSeconds:isTimed?45:null,
            targetDistanceMeters:null,repsMax:null,targetDurationMaxSeconds:null,
            targetRirMin:null,targetRirMax:null,countingMode:'TOTAL'});
    }
    // Preserve exact legacy values; constrain only a deliberate edit.
    function constrain(value,min,max){
        if(!Number.isSafeInteger(value)||!Number.isSafeInteger(min)||!Number.isSafeInteger(max)||min>max)return null;
        return Math.max(min,Math.min(max,value));
    }
    function bounds(low,high,min,max){
        const lower=constrain(low,min,max);
        if(lower===null)return null;
        const upper=constrain(high,lower,max);
        return upper===null?null:{low:lower,high:upper};
    }
    function display(e,timed,formatTime){
        const low=timed?e.targetDurationSeconds:e.reps;
        const high=timed?e.targetDurationMaxSeconds:e.repsMax;
        const range=high!=null&&high!==low;
        const format=timed?formatTime:String;
        const rir=e.targetRirMin==null?'—':String(e.targetRirMin)+
            (e.targetRirMax!=null&&e.targetRirMax!==e.targetRirMin?'–'+e.targetRirMax:'');
        return {target:positive(low)?format(low)+(range&&high!==low?'–'+format(high):''):'—',
            range,rir:timed?'—':rir,perSide:e.countingMode==='PER_SIDE'};
    }
    const api=Object.freeze({extensions,valid,label,switchUnit,supportsPerSide,normalizeVariant,multiplier,constrain,bounds,display});
    if(typeof module!=='undefined'&&module.exports)module.exports=api;
    root.FitCorePlanTargets=api;
})(typeof globalThis!=='undefined'?globalThis:this);
