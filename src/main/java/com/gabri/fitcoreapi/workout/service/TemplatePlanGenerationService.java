package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.WorkoutDayTemplateRepository;
import com.gabri.fitcoreapi.workout.repository.WorkoutPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;

/** Internal materialization of validated definitions; no public route or implicit activation/replacement. */
@Service
public class TemplatePlanGenerationService {
    private final WorkoutDayTemplateRepository templates;
    private final WorkoutPlanRepository plans;
    private final UserRepository users;
    public TemplatePlanGenerationService(WorkoutDayTemplateRepository templates,WorkoutPlanRepository plans,UserRepository users){
        this.templates=templates;this.plans=plans;this.users=users;
    }

    public record Selection(String code,int version,Set<TemplateCapability> inventory,Map<Integer,Integer> preferences){
        public Selection(String code,int version,Set<TemplateCapability> inventory){this(code,version,inventory,Map.of());}
        public Selection {
            if(code==null||code.isBlank()||version<1)throw new IllegalArgumentException("Explicit template code and version required");
            inventory=Set.copyOf(Objects.requireNonNull(inventory,"Explicit inventory is required"));
            preferences=Map.copyOf(Objects.requireNonNull(preferences,"Explicit preference map required"));
        }
    }
    public record GeneratedDay(WorkoutDay day,TemplateValidationService.Report report) {}
    public record GeneratedPlan(WorkoutPlan plan,List<TemplateValidationService.Report> reports) {}

    /** A fresh unsaved day for a future plan editor; never shares mutable prescription objects. */
    @Transactional(readOnly=true)
    public GeneratedDay materializeDay(Selection selection,int dayOrder){
        if(dayOrder<1)throw new IllegalArgumentException("Day order must be positive");
        var template=templates.findByCodeAndVersion(selection.code(),selection.version())
                .orElseThrow(()->new ResourceNotFoundException("Template version not found"));
        var report=TemplateValidationService.validate(template,selection.inventory(),selection.preferences());
        if(!report.readyForGeneration())
            throw new BusinessRuleException("Template cannot be generated: "+report.issues().stream()
                    .filter(i->i.severity()!=TemplateValidationService.Severity.WARNING)
                    .map(i->i.code()+(i.step()==null?"":" at step "+i.step())).toList());
        var day=new WorkoutDay(template.getName(),dayOrder,template.getDayType());
        day.setDayTypeManual(true);
        day.recordTemplateOrigin(template.getCode(),template.getVersion());
        var selected=report.resolution().steps();
        for(var step:template.getOrderedSteps()){
            if(step.isCardio()){
                var b=step.cardioBlock();var p=b.getPrescription();
                day.addCardioBlock(new WorkoutDayCardioBlock(step.order(),new CardioPrescription(
                        p.getModality(),p.getPhase(),p.getIntensity(),p.getDurationMinSeconds(),p.getDurationMaxSeconds(),
                        p.getTargetDistanceMeters()),b.getInstructions()));
            }else{
                var choice=selected.stream().filter(s->s.order()==step.order()).findFirst().orElseThrow().selected();
                var option=step.options().stream().filter(o->o.getOptionOrder()==choice.optionOrder()
                        &&o.getVariant().getCode().equals(choice.variantCode())).findFirst().orElseThrow();
                var p=option.getPrescription();
                boolean timed=p.getUnit()==TrainingPrescription.Unit.SECONDS;
                var exercise=new WorkoutExercise(option.getVariant(),p.getSets(),timed?null:p.getTargetMin(),
                        p.getRestSeconds(),step.order(),timed?p.getTargetMin():null,null);
                exercise.configureTargetExtensions(timed?null:p.getTargetMax(),timed?p.getTargetMax():null,
                        p.getTargetRirMin(),p.getTargetRirMax());
                exercise.configureCountingMode(p.getCountingMode());
                exercise.configureExecutionCues(option.getRationale(),option.getRequirementNotes());
                day.addWorkoutExercise(exercise);
            }
        }
        for(var c:template.getCircuits())day.addCircuit(c.getName(),c.getFirstExerciseOrder(),c.getLastExerciseOrder(),
                c.getRounds(),c.getTransitionRestSeconds(),c.getRoundRestSeconds(),c.getInstructions());
        // Re-run the saved-day grouping invariants after converting.
        day.getExecutionBlocks();
        return new GeneratedDay(day,report);
    }

    /** Explicit creation of a first active plan only. No replacement of any current active plan. */
    @Transactional
    public GeneratedPlan createInitialPlan(Long userId,String name,String description,LocalDate startDate,List<Selection> selections){
        if(name==null||name.isBlank()||name.length()>120||description!=null&&description.length()>1000||startDate==null)
            throw new BusinessRuleException("Invalid plan metadata");
        var requested=List.copyOf(Objects.requireNonNull(selections,"Explicit days required"));
        if(requested.isEmpty())throw new BusinessRuleException("At least one template day required");
        var user=users.findForTemplatePlanUpdate(userId).orElseThrow(()->new ResourceNotFoundException("User not found"));
        if(plans.findByUserAndActiveTrue(user).isPresent())
            throw new BusinessRuleException("There is already an active plan; use an explicit plan revision");
        var plan=new WorkoutPlan(UUID.randomUUID(),name,description,1,true,startDate,null);
        plan.setUser(user);
        var reports=new ArrayList<TemplateValidationService.Report>();
        for(int i=0;i<requested.size();i++){
            var generated=materializeDay(requested.get(i),i+1);
            plan.addWorkoutDay(generated.day());reports.add(generated.report());
        }
        return new GeneratedPlan(plans.save(plan),List.copyOf(reports));
    }
}
