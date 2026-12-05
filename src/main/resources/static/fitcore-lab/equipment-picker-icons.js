/*
 * FitCore equipment picker artwork (phases 1–5).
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
        BARBELL:'./equipment-icon-barbell.svg?v=2',
        DUMBBELL:'./equipment-icon-dumbbell.svg?v=2',
        EZ_BAR:'./equipment-icon-ez-bar.svg?v=2',
        CABLE:'./equipment-icon-cable.svg?v=2',
        MACHINE_SELECTORISED:'./equipment-icon-machine-selectorised.svg?v=2',
        MACHINE_PLATE_LOADED:'./equipment-icon-machine-plate-loaded.svg?v=2',
        SMITH_MACHINE:'./equipment-icon-smith-machine.svg?v=2',
        BODYWEIGHT:'./equipment-icon-bodyweight.svg?v=2',
        TRAP_BAR:'./equipment-icon-trap-bar.svg?v=2',
        KETTLEBELL:'./equipment-icon-kettlebell.svg?v=2',
        WEIGHT_PLATE:'./equipment-icon-weight-plate.svg?v=2',
        BENCH:'./equipment-icon-bench.svg?v=2',
        BAND:'./equipment-icon-band.svg?v=2',
        MEDICINE_BALL:'./equipment-icon-medicine-ball.svg?v=2',
        AB_WHEEL:'./equipment-icon-ab-wheel.svg?v=2'
    });
    // Reuse the EXACT same asset as the 'Todos los músculos' picker.
    // No duplicate image or copied Base64 is stored in this repository.
    const ALL_EQUIPMENT_ICON='./muscle-icon-all.svg?v=2';
    const ABBREVIATIONS=Object.freeze({
        WRIST_ROLLER:'RM',NONE:'SE'
    });
    function icon(code,options={}){
        const selected=String(code||'');
        const css=options.className||'fitcore-equipment-icon';
        if(!/^[a-zA-Z0-9 _-]+$/.test(css))throw new TypeError('Invalid icon class');
        const asset=selected?IMAGES[selected]:ALL_EQUIPMENT_ICON;
        if(asset){
            return '<svg class="'+css+' ei-premium" viewBox="0 0 64 64" '+
                'focusable="false" aria-hidden="true" xmlns="http://www.w3.org/2000/svg">'+
                '<image href="'+asset+'" x="0" y="0" width="64" height="64" '+
                'preserveAspectRatio="xMidYMid meet"/></svg>';
        }
        // Neutral placeholders remain for equipment not illustrated yet.
        if(selected && !EQUIPMENT.includes(selected))throw new RangeError('Unknown equipment: '+selected);
        return '<svg class="'+css+' ei-placeholder" viewBox="0 0 64 64" focusable="false" '+
            'aria-hidden="true" xmlns="http://www.w3.org/2000/svg">'+
            '<circle cx="32" cy="32" r="30" fill="#eff8e8"/>'+
            '<circle cx="32" cy="32" r="22" fill="none" stroke="#c0d7bc" stroke-width="1.5"/>'+
            '<text x="32" y="38" text-anchor="middle" fill="#174c3b" font-size="16" '+
            'font-weight="800" font-family="system-ui,sans-serif">'+ABBREVIATIONS[selected]+'</text></svg>';
    }
    return Object.freeze({EQUIPMENT,IMAGES,ALL_EQUIPMENT_ICON,icon});
});
