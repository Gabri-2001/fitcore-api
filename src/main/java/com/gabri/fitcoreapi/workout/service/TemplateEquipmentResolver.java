package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.WorkoutDayTemplateRepository;
import com.gabri.fitcoreapi.exercise.domain.Laterality;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Internal read-only selection. Availability is not a fitness, medical or technique assessment. */
@Service
public class TemplateEquipmentResolver {
    private final WorkoutDayTemplateRepository repository;
    public TemplateEquipmentResolver(WorkoutDayTemplateRepository repository){this.repository=repository;}

    public enum Status { AVAILABLE, MISSING_CAPABILITIES, UNREVIEWED_REQUIREMENTS, INELIGIBLE_VARIANT }
    public record Dose(int sets,String unit,int min,int max,String countingMode,Integer rirMin,Integer rirMax,int restSeconds) {
        static Dose from(TrainingPrescription p){return new Dose(p.getSets(),p.getUnit().name(),p.getTargetMin(),p.getTargetMax(),
                p.getCountingMode().name(),p.getTargetRirMin(),p.getTargetRirMax(),p.getRestSeconds());}
    }
    public record Option(int optionOrder,String variantCode,Dose dose,String rationale,String requirementNotes,
                         Status status,List<TemplateCapability> required,List<TemplateCapability> missing) {}
    public record Cardio(String modality,String phase,String intensity,int minSeconds,int maxSeconds,
                         java.math.BigDecimal targetDistanceMeters,String instructions,
                         Status status,List<TemplateCapability> required,List<TemplateCapability> missing) {}
    public record Step(int order,Option selected,List<Option> options,Cardio cardio) {
        public boolean available(){return cardio!=null?cardio.status()==Status.AVAILABLE:selected!=null;}
    }
    public record Circuit(String name,int firstOrder,int lastOrder,int rounds,int transitionRestSeconds,int roundRestSeconds,String instructions) {}
    public record Resolution(String code,int version,String dayType,String experienceLevel,
                             boolean fullyAvailable,List<Step> steps,List<Integer> blockedOrders,List<Circuit> circuits) {}

    @Transactional(readOnly=true)
    public Resolution resolve(String code,int version,Set<TemplateCapability> inventory){
        return resolve(repository.findByCodeAndVersion(code,version)
                .orElseThrow(()->new ResourceNotFoundException("Template version not found")),inventory);
    }

    /** Caller must supply the complete aggregate (or be inside a persistence transaction). */
    public static Resolution resolve(WorkoutDayTemplate template,Set<TemplateCapability> inventory){
        return resolve(template,inventory,Map.of());
    }

    /** Explicit preferences identify reviewed option positions, never arbitrary variants. */
    public static Resolution resolve(WorkoutDayTemplate template,Set<TemplateCapability> inventory,Map<Integer,Integer> preferences){
        var available=Set.copyOf(Objects.requireNonNull(inventory,"Explicit inventory is required"));
        var choices=Map.copyOf(Objects.requireNonNull(preferences,"Explicit preference map required"));
        var remaining=new HashSet<>(choices.keySet());
        var steps=new ArrayList<Step>();
        for(var step:template.getOrderedSteps()){
            if(step.isCardio()){
                var b=step.cardioBlock();var p=b.getPrescription();
                var required=BeginnerTemplateRequirements.forCardio(p.getModality());
                var missing=missing(required,available);
                steps.add(new Step(step.order(),null,List.of(),new Cardio(p.getModality().name(),p.getPhase().name(),
                        p.getIntensity().name(),p.getDurationMinSeconds(),p.getDurationMaxSeconds(),p.getTargetDistanceMeters(),
                        b.getInstructions(),missing.isEmpty()?Status.AVAILABLE:Status.MISSING_CAPABILITIES,ordered(required),missing)));
            }else{
                var options=step.options().stream().map(o->evaluate(template,o,available)).toList();
                var preferred=choices.get(step.order());
                Option selected;
                if(preferred!=null){
                    remaining.remove(step.order());
                    var option=options.stream().filter(o->o.optionOrder()==preferred).findFirst()
                            .orElseThrow(()->new BusinessRuleException("Unknown option at step "+step.order()));
                    // An explicit choice that becomes unavailable must not silently fall back.
                    selected=option.status()==Status.AVAILABLE?option:null;
                }else selected=options.stream().filter(o->o.status()==Status.AVAILABLE).findFirst().orElse(null);
                steps.add(new Step(step.order(),selected,options,null));
            }
        }
        if(!remaining.isEmpty())throw new BusinessRuleException("Preferences refer to unknown or cardio steps: "+new TreeSet<>(remaining));
        var blocked=steps.stream().filter(s->!s.available()).map(Step::order).toList();
        var circuits=template.getCircuits().stream().map(c->new Circuit(c.getName(),c.getFirstExerciseOrder(),
                c.getLastExerciseOrder(),c.getRounds(),c.getTransitionRestSeconds(),c.getRoundRestSeconds(),c.getInstructions())).toList();
        boolean validStructure=template.getDayType()==WorkoutDayType.REST?steps.isEmpty():!steps.isEmpty();
        return new Resolution(template.getCode(),template.getVersion(),template.getDayType().name(),template.getExperienceLevel().name(),
                validStructure&&blocked.isEmpty(),List.copyOf(steps),blocked,circuits);
    }

    private static Option evaluate(WorkoutDayTemplate template,WorkoutTemplateExercise o,Set<TemplateCapability> inventory){
        var v=o.getVariant();var p=o.getPrescription();
        var known=BeginnerTemplateRequirements.forVariant(v.getCode());
        var required=new HashSet<>(known.orElse(Set.of()));
        // Catalogue facility requirements remain mandatory even if a reviewed registry entry changes.
        boolean facilityKnown=v.getRequiredFacility()!=null;
        if(facilityKnown)switch(v.getRequiredFacility()){
            case NONE -> {}
            case WALL -> required.add(TemplateCapability.WALL);
            case BENCH -> { if(!required.contains(TemplateCapability.INCLINE_BENCH)&&!required.contains(TemplateCapability.FLAT_BENCH))
                                required.add(TemplateCapability.FLAT_BENCH); }
            case PULL_UP_BAR -> required.add(TemplateCapability.PULL_UP_BAR);
            case PARALLEL_BARS -> required.add(TemplateCapability.PARALLEL_BARS);
            case CAPTAINS_CHAIR -> required.add(TemplateCapability.CAPTAINS_CHAIR);
            case ANKLE_ANCHOR -> required.add(TemplateCapability.ANKLE_ANCHOR);
        }
        boolean eligible=v.isActive()&&v.getExercise()!=null&&v.getExercise().isActive()
                &&p.getUnit().name().equals(v.getExercise().getDefaultUnit())
                &&(template.getExperienceLevel()!=WorkoutDayTemplate.ExperienceLevel.BEGINNER||!v.isRequiresCaution())
                &&(p.getCountingMode()!=TrainingPrescription.CountingMode.PER_SIDE
                ||v.getLaterality()==Laterality.UNILATERAL||v.getLaterality()==Laterality.ALTERNATING||v.getLaterality()==Laterality.ISO_LATERAL);
        var missing=missing(required,inventory);
        var status=!eligible?Status.INELIGIBLE_VARIANT:known.isEmpty()||!facilityKnown?Status.UNREVIEWED_REQUIREMENTS:
                missing.isEmpty()?Status.AVAILABLE:Status.MISSING_CAPABILITIES;
        return new Option(o.getOptionOrder(),v.getCode(),Dose.from(p),o.getRationale(),o.getRequirementNotes(),status,ordered(required),missing);
    }
    private static List<TemplateCapability> ordered(Set<TemplateCapability> values){return values.stream().sorted().toList();}
    private static List<TemplateCapability> missing(Set<TemplateCapability> required,Set<TemplateCapability> available){
        return required.stream().filter(c->!available.contains(c)).sorted().toList();
    }
}
