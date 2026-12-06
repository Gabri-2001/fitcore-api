package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.service.TemplateCatalogService;
import com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService;
import java.util.*;

/** A confirmed, frozen source selection. Custom edits are separate from the source validation. */
public record TemplateImportRequest(String code,Integer version,List<String> inventory,
                                    List<Preference> preferences,boolean customized) {
    public record Preference(Integer stepOrder,Integer optionOrder) {}

    public TemplatePlanGenerationService.Selection toSelection(){
        if(version==null||!TemplateCatalogService.supportsSelection(code,version))
            throw new BusinessRuleException("Plantilla o versión no disponible");
        if(inventory==null||inventory.size()>TemplateCapability.values().length||preferences==null||preferences.size()>100)
            throw new BusinessRuleException("Confirma el equipamiento y las opciones de la plantilla");
        var capabilities=EnumSet.noneOf(TemplateCapability.class);
        for(String item:inventory){
            if(item==null)throw new BusinessRuleException("Equipamiento no válido");
            TemplateCapability capability;
            try{capability=TemplateCapability.valueOf(item);}
            catch(IllegalArgumentException ex){throw new BusinessRuleException("Equipamiento no válido");}
            if(!capabilities.add(capability))throw new BusinessRuleException("Equipamiento duplicado");
        }
        var options=new HashMap<Integer,Integer>();
        for(var p:preferences){
            if(p==null||p.stepOrder()==null||p.optionOrder()==null||p.stepOrder()<1||p.optionOrder()<1
                    ||options.putIfAbsent(p.stepOrder(),p.optionOrder())!=null)
                throw new BusinessRuleException("Selección de plantilla no válida");
        }
        return new TemplatePlanGenerationService.Selection(code,version,capabilities,options);
    }
}
