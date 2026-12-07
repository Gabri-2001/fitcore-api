(function(root,factory){const api=factory();if(typeof module==='object'&&module.exports)module.exports=api;else root.FitCoreEnduranceHistory=api;})(typeof globalThis!=='undefined'?globalThis:this,function(){
    'use strict';
    const TYPES={RUN:'Carrera',TRAIL_RUN:'Trail running',TREADMILL:'Cinta',WALK:'Caminata',BIKE:'Ciclismo'};
    function localDate(d){return d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0');}
    function date(a){return a.sessionDate||localDate(new Date(a.startedAt));}
    function filter(values,type='all',days='all',now=new Date()){
        const lower=new Date(now.getFullYear(),now.getMonth(),now.getDate());
        if(days!=='all')lower.setDate(lower.getDate()-Number(days)+1);
        return values.filter(a=>(type==='all'||a.activityType===type)&&(days==='all'||(date(a)>=localDate(lower)&&date(a)<=localDate(now))))
            .sort((a,b)=>date(b).localeCompare(date(a))||(b.startedAt||'').localeCompare(a.startedAt||'')||a.key.localeCompare(b.key));
    }
    function summary(values){const known=values.filter(a=>a.distanceMeters!=null);
        return {count:values.length,elapsedSeconds:values.reduce((s,a)=>s+(a.elapsedSeconds||0),0),distanceMeters:Math.round(known.reduce((s,a)=>s+Number(a.distanceMeters),0)*100)/100,
            distanceCount:known.length,sessionCount:values.filter(a=>a.source==='WORKOUT_SESSION').length};
    }
    function daily(values){const days=new Map();for(const a of values){const key=date(a);days.set(key,(days.get(key)||0)+a.elapsedSeconds);}
        return [...days].sort(([a],[b])=>b.localeCompare(a)).slice(0,14).map(([date,elapsedSeconds])=>({date,elapsedSeconds})).reverse();}
    function durationLabel(seconds){const h=Math.floor(seconds/3600),m=Math.floor(seconds%3600/60),s=seconds%60;return [h?h+' h':'',m?m+' min':'',s?s+' s':''].filter(Boolean).join(' ')||'0 min';}
    return Object.freeze({TYPES,date,filter,summary,daily,durationLabel});
});
