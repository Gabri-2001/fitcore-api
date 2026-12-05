/*
 * FitCore equipment picker artwork (phase 1).
 * Codes match the existing exercise variants; no filtering logic is duplicated.
 * Add exactly three approved independent assets per development phase.
 */
(function(root,factory){
    'use strict';
    const api=factory();
    if(typeof module==='object'&&module.exports)module.exports=api;
    else root.FitCoreEquipmentIcons=api;
})(typeof globalThis!=='undefined'?globalThis:this,function(){
    'use strict';
    const EQUIPMENT=Object.freeze([
        'BARBELL','DUMBBELL','EZ_BAR','CABLE','MACHINE_SELECTORISED',
        'MACHINE_PLATE_LOADED','SMITH_MACHINE','BODYWEIGHT','TRAP_BAR',
        'KETTLEBELL','WEIGHT_PLATE','BENCH','BAND','MEDICINE_BALL',
        'AB_WHEEL','WRIST_ROLLER','NONE'
    ]);
    const IMAGES=Object.freeze({
        BARBELL:'./equipment-icon-barbell.svg?v=1',
        DUMBBELL:'./equipment-icon-dumbbell.svg?v=1',
        EZ_BAR:'./equipment-icon-ez-bar.svg?v=1'
    });
    const ABBREVIATIONS=Object.freeze({
        CABLE:'PO',MACHINE_SELECTORISED:'MP',MACHINE_PLATE_LOADED:'MD',
        SMITH_MACHINE:'SM',BODYWEIGHT:'PC',TRAP_BAR:'BH',
        KETTLEBELL:'PR',WEIGHT_PLATE:'DI',BENCH:'BA',BAND:'BD',
        MEDICINE_BALL:'BM',AB_WHEEL:'RA',WRIST_ROLLER:'RM',NONE:'SE'
    });
    function icon(code,options={}){
        const selected=String(code||'');
        const css=options.className||'fitcore-equipment-icon';
        if(!/^[a-zA-Z0-9 _-]+$/.test(css))throw new TypeError('Invalid icon class');
        if(Object.prototype.hasOwnProperty.call(IMAGES,selected)){
            return '<svg class="'+css+' ei-premium" viewBox="0 0 64 64" '+
                'focusable="false" aria-hidden="true" xmlns="http://www.w3.org/2000/svg">'+
                '<image href="'+IMAGES[selected]+'" x="0" y="0" width="64" height="64" '+
                'preserveAspectRatio="xMidYMid meet"/></svg>';
        }
        // Neutral temporary glyphs for later phases, never misrepresenting
        // other machines as one of the three completed equipment illustrations.
        if(selected && !EQUIPMENT.includes(selected))throw new RangeError('Unknown equipment: '+selected);
        if(!selected){
            return '<svg class="'+css+' ei-placeholder" viewBox="0 0 64 64" focusable="false" '+
                'aria-hidden="true" xmlns="http://www.w3.org/2000/svg">'+
                '<circle cx="32" cy="32" r="30" fill="#eff8e8"/>'+
                '<path d="M13 21l19-9 19 9-19 9zM13 32l19 9 19-9M13 43l19 9 19-9" '+
                'fill="none" stroke="#174c3b" stroke-width="3" stroke-linejoin="round"/>'+
                '<path d="M13 32l19 9 19-9" stroke="#a9ef4c" stroke-width="3" fill="none"/></svg>';
        }
        return '<svg class="'+css+' ei-placeholder" viewBox="0 0 64 64" focusable="false" '+
            'aria-hidden="true" xmlns="http://www.w3.org/2000/svg">'+
            '<circle cx="32" cy="32" r="30" fill="#eff8e8"/>'+
            '<circle cx="32" cy="32" r="22" fill="none" stroke="#c0d7bc" stroke-width="1.5"/>'+
            '<text x="32" y="38" text-anchor="middle" fill="#174c3b" font-size="16" '+
            'font-weight="800" font-family="system-ui,sans-serif">'+ABBREVIATIONS[selected]+'</text></svg>';
    }
    return Object.freeze({EQUIPMENT,IMAGES,icon});
});
