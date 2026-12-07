package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.repository.ExerciseVariantRepository;
import com.gabri.fitcoreapi.exercise.repository.ExerciseMuscleActivationRepository;
import com.gabri.fitcoreapi.workout.domain.BeginnerTemplateRequirements;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.util.*;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalExerciseSelectionService {
    private final PersonalPlanningContextService contexts;
    private final ExerciseVariantRepository variants;
    private final ExerciseMuscleActivationRepository activations;
    public PersonalExerciseSelectionService(PersonalPlanningContextService contexts,ExerciseVariantRepository variants,
            ExerciseMuscleActivationRepository activations){
        this.contexts=contexts;this.variants=variants;this.activations=activations;
    }
    public record Result(PersonalPlanningContextService.Result assessment,PersonalExerciseSelection.Report selection,
                         List<String> reviewedCodesAbsentFromActiveCatalogue,boolean canGenerate,boolean canSave){
        public Result{reviewedCodesAbsentFromActiveCatalogue=List.copyOf(reviewedCodesAbsentFromActiveCatalogue);}
    }
    public Result inspect(Long userId,PersonalPlanningContextService.Request request){
        var assessment=contexts.assess(userId,request);
        if(!assessment.readyForCandidateSelection())return new Result(assessment,null,List.of(),false,false);
        var active=variants.findByActiveTrueOrderByNameAsc();
        var reviewed=BeginnerTemplateRequirements.reviewedVariantCodes();
        var ids=active.stream().filter(v->reviewed.contains(v.getCode())).map(v->v.getId()).toList();
        var maps=new HashMap<Long,List<Activation>>();
        if(!ids.isEmpty())for(var a:activations.findByExerciseVariantIdIn(ids)){
            var m=a.getMuscle();maps.computeIfAbsent(a.getExerciseVariant().getId(),k->new ArrayList<>())
                    .add(new Activation(m.getCode(),m.getMuscleGroup(),a.getRole(),a.getEvidenceLevel(),a.getMappingVersion(),
                            m.isVisualOnlyRegion(),m.isActive()));
        }
        var rows=active.stream().map(v->{
            var e=v.getExercise();
            return new PersonalExerciseSelection.Variant(v.getCode(),v.getName(),e.getCode(),e.getExerciseCategory(),e.getMovementPattern(),
                    v.getContractionType(),v.getLaterality(),e.getDefaultUnit(),e.isActive()&&v.isActive(),v.isRequiresCaution(),
                    v.getPracticality(),v.getFocusEvidenceLevel(),BeginnerTemplateRequirements.forVariant(v.getCode()).orElse(null),
                    maps.getOrDefault(v.getId(),List.of()));
        }).toList();
        var absent=new TreeSet<>(reviewed);active.forEach(v->{if(v.getExercise().isActive())absent.remove(v.getCode());});
        return new Result(assessment,PersonalExerciseSelection.select(assessment.context(),rows),List.copyOf(absent),false,false);
    }
}
