package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;

/** Internal, read-only canonical draft construction. No user lock or save until explicit import phase. */
@Service
@Transactional(readOnly=true)
public class WeeklyPlanDraftService {
    private final WeeklyProgramCatalogService catalog;
    private final TemplatePlanGenerationService generator;
    public WeeklyPlanDraftService(WeeklyProgramCatalogService catalog,TemplatePlanGenerationService generator){
        this.catalog=catalog;this.generator=generator;
    }
    public record Selection(String code,int version,Set<TemplateCapability> inventory,
            Map<Integer,Map<Integer,Integer>> preferences,WeeklyProgramValidationService.Constraints constraints,
            LocalDate anchorDate) {
        public Selection {
            if(code==null||code.isBlank()||version<1||anchorDate==null||constraints==null)
                throw new BusinessRuleException("Explicit weekly version, date and constraints required");
            inventory=Set.copyOf(Objects.requireNonNull(inventory));
            var copy=new TreeMap<Integer,Map<Integer,Integer>>();
            Map.copyOf(preferences).forEach((d,p)->copy.put(d,Map.copyOf(p)));
            preferences=Map.copyOf(copy);
        }
    }
    public record Draft(WorkoutPlan plan,WeeklyProgramCatalogService.Preview preview) {
        public WorkoutPlanDetailResponse detail(){return WorkoutPlanDetailResponse.from(plan);}
    }
    public Draft materialize(Selection selection){
        // Re-run the same exposure gate and validation used by the selector.
        var preview=catalog.preview(selection.code(),selection.version(),selection.inventory(),selection.preferences(),selection.constraints());
        if(!preview.technicalReady())throw new BusinessRuleException("Weekly program is not technically compatible");
        // Freeze every exercise occurrence, including automatically selected options. Cardio/rest have no option.
        var expected=new TreeMap<Integer,Map<Integer,Integer>>();
        for(var d:preview.selections()){
            var choices=new TreeMap<Integer,Integer>();
            for(var step:d.resolution().steps())if(step.selected()!=null)
                choices.put(step.order(),step.selected().optionOrder());
            if(!choices.isEmpty())expected.put(d.dayIndex(),Map.copyOf(choices));
        }
        if(!expected.equals(selection.preferences()))
            throw new BusinessRuleException("Confirm every selected exercise for every weekly occurrence");
        var p=preview.program();
        var plan=new WorkoutPlan(UUID.randomUUID(),p.name(),p.description(),1,false,selection.anchorDate(),null);
        plan.recordWeeklyOrigin(p.code(),p.version(),selection.anchorDate());
        int order=1;
        for(var slot:p.days()){
            if(slot.rest())continue;
            var day=generator.materializeDay(new TemplatePlanGenerationService.Selection(slot.code(),slot.version(),
                    selection.inventory(),expected.getOrDefault(slot.dayIndex(),Map.of())),order++).day();
            day.assignWeekPosition(slot.dayIndex());
            plan.addWorkoutDay(day);
        }
        return new Draft(plan,preview);
    }
}
