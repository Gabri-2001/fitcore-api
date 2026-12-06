package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.WorkoutDayTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.*;

/** Authenticated development-library previews. No plan, session or user inventory writes. */
@Service
@Transactional(readOnly=true)
public class TemplateCatalogService {
    private static final int CATALOG_VERSION=2;
    private static final List<WorkoutDayType> DISPLAY_ORDER=List.of(
        WorkoutDayType.FULL_BODY,WorkoutDayType.PUSH,WorkoutDayType.PULL,WorkoutDayType.LEGS,
        WorkoutDayType.UPPER,WorkoutDayType.LOWER,WorkoutDayType.ARMS,WorkoutDayType.CORE,
        WorkoutDayType.CONDITIONING,WorkoutDayType.MIXED,WorkoutDayType.CARDIO,WorkoutDayType.MOBILITY,WorkoutDayType.REST);
    private static final Set<String> CODES=Set.copyOf(DISPLAY_ORDER.stream()
        .map(t->"fitcore-beginner-"+t.name().toLowerCase(Locale.ROOT).replace('_','-')).toList());
    private final WorkoutDayTemplateRepository repository;
    public TemplateCatalogService(WorkoutDayTemplateRepository repository){this.repository=repository;}

    public record Summary(String code,int version,String name,WorkoutDayType dayType,
            WorkoutDayTemplate.ExperienceLevel experienceLevel,String description,int exerciseCount,int alternativeCount,
            long plannedExerciseSets,int cardioBlockCount,long cardioMinSeconds,long cardioMaxSeconds,int circuitCount,
            String reviewStatus) {}
    public record ExerciseOption(int optionOrder,String variantCode,String variantName,String exerciseCode,String exerciseName,
            String thumbnailUrl,String imageUrl,String imageAltText,TemplateEquipmentResolver.Dose dose,
            String rationale,String requirementNotes,List<TemplateCapability> required) {}
    public record CardioBlock(String modality,String phase,String intensity,int durationMinSeconds,int durationMaxSeconds,
            java.math.BigDecimal targetDistanceMeters,String instructions,List<TemplateCapability> required) {}
    public record Step(int order,List<ExerciseOption> options,CardioBlock cardio) {}
    public record Detail(Summary template,List<Step> steps,List<TemplateEquipmentResolver.Circuit> circuits,
            List<TemplateValidationService.Issue> reviewWarnings) {}
    public record Preview(Summary template,boolean definitionValid,boolean readyForGeneration,
            List<TemplateValidationService.Issue> issues,TemplateEquipmentResolver.Resolution resolution) {}

    public List<Summary> list(WorkoutDayType dayType,WorkoutDayTemplate.ExperienceLevel experienceLevel,String query){
        if(query!=null&&query.length()>120)throw new BusinessRuleException("Search must not exceed 120 characters");
        String term=normalize(query);
        return repository.findByCodeInAndVersionOrderByCodeAsc(CODES,CATALOG_VERSION).stream()
            .filter(TemplateCatalogService::exposed)
            .filter(t->dayType==null||t.getDayType()==dayType)
            .filter(t->experienceLevel==null||t.getExperienceLevel()==experienceLevel)
            .filter(t->term.isEmpty()||normalize(t.getName()+" "+t.getCode()+" "+(t.getDescription()==null?"":t.getDescription())).contains(term))
            .filter(t->definitionIssues(t).stream().noneMatch(i->i.severity()==TemplateValidationService.Severity.ERROR))
            .sorted(Comparator.comparingInt(t->DISPLAY_ORDER.indexOf(t.getDayType())))
            .map(TemplateCatalogService::summary).toList();
    }

    public Detail detail(String code,int version){
        return describe(load(code,version));
    }

    /** Neutral projection for an already authorized exact daily definition, including weekly-only days. */
    static Detail describe(WorkoutDayTemplate t){
        var issues=definitionIssues(t);
        if(issues.stream().anyMatch(i->i.severity()==TemplateValidationService.Severity.ERROR))
            throw new BusinessRuleException("Template definition is not valid for preview");
        // Full inventory is used only to derive reviewed requirements. Never expose this as user availability.
        var requirements=TemplateEquipmentResolver.resolve(t,EnumSet.allOf(TemplateCapability.class));
        var steps=new ArrayList<Step>();
        for(var step:t.getOrderedSteps()){
            var resolved=requirements.steps().stream().filter(s->s.order()==step.order()).findFirst().orElseThrow();
            if(step.isCardio()){
                var c=resolved.cardio();
                steps.add(new Step(step.order(),List.of(),new CardioBlock(c.modality(),c.phase(),c.intensity(),
                    c.minSeconds(),c.maxSeconds(),c.targetDistanceMeters(),c.instructions(),c.required())));
            }else{
                var options=step.options().stream().map(o->{
                    var v=o.getVariant();var e=v.getExercise();
                    var r=resolved.options().stream().filter(x->x.optionOrder()==o.getOptionOrder()).findFirst().orElseThrow();
                    return new ExerciseOption(o.getOptionOrder(),v.getCode(),v.getName(),e.getCode(),e.getName(),
                        v.getThumbnailUrl(),v.getImageUrl(),v.getImageAltText(),r.dose(),r.rationale(),r.requirementNotes(),r.required());
                }).toList();
                steps.add(new Step(step.order(),options,null));
            }
        }
        return new Detail(summary(t),List.copyOf(steps),requirements.circuits(),issues);
    }

    public Preview preview(String code,int version,Set<TemplateCapability> inventory){
        return preview(code,version,inventory,Map.of());
    }

    public Preview preview(String code,int version,Set<TemplateCapability> inventory,Map<Integer,Integer> preferences){
        if(inventory==null||inventory.stream().anyMatch(Objects::isNull))
            throw new BusinessRuleException("Explicit inventory required; use an empty array for no confirmed equipment");
        var t=load(code,version);
        var report=TemplateValidationService.validate(t,inventory,preferences);
        if(!report.definitionValid())throw new BusinessRuleException("Template definition is not valid for preview");
        return new Preview(summary(t),report.definitionValid(),report.readyForGeneration(),report.issues(),report.resolution());
    }

    /** Only the explicitly selected V51 library is exposed, not arbitrary future or test definitions. */
    public static boolean supportsSelection(String code,int version){return code!=null&&CODES.contains(code)&&version==CATALOG_VERSION;}

    private WorkoutDayTemplate load(String code,int version){
        if(!supportsSelection(code,version))
            throw new ResourceNotFoundException("Template version not available in selector");
        return repository.findByCodeAndVersion(code,version).filter(TemplateCatalogService::exposed)
            .orElseThrow(()->new ResourceNotFoundException("Template version not available in selector"));
    }
    private static boolean exposed(WorkoutDayTemplate t){
        return CODES.contains(t.getCode())&&t.getVersion()==CATALOG_VERSION
            &&t.getExperienceLevel()==WorkoutDayTemplate.ExperienceLevel.BEGINNER
            &&DISPLAY_ORDER.contains(t.getDayType())
            &&t.getCode().equals("fitcore-beginner-"+t.getDayType().name().toLowerCase(Locale.ROOT).replace('_','-'));
    }
    private static List<TemplateValidationService.Issue> definitionIssues(WorkoutDayTemplate t){
        return TemplateValidationService.validateDefinition(t);
    }
    private static Summary summary(WorkoutDayTemplate t){
        var primary=t.getPrimaryExercises().size();
        var cardio=t.getCardioBlocks();
        return new Summary(t.getCode(),t.getVersion(),t.getName(),t.getDayType(),t.getExperienceLevel(),t.getDescription(),
            primary,t.getExercises().size()-primary,t.getPlannedPrimarySets(),cardio.size(),
            cardio.stream().mapToLong(b->b.getPrescription().getDurationMinSeconds()).sum(),
            cardio.stream().mapToLong(b->b.getPrescription().getDurationMaxSeconds()).sum(),t.getCircuits().size(),
            "PENDING_PROFESSIONAL_REVIEW");
    }
    private static String normalize(String s){
        return s==null?"":Normalizer.normalize(s.strip().toLowerCase(Locale.ROOT),Normalizer.Form.NFD)
            .replaceAll("\\p{M}+","");
    }
}
