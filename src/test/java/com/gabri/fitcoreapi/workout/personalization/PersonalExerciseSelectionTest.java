package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalExerciseSelection.*;

class PersonalExerciseSelectionTest {
    private PersonalPlanningContext context(ProgramGoal focus,List<MuscleGroup> priorities,Set<TemplateCapability> inventory,Set<String> excluded){
        return new PersonalPlanningContext(1L,LocalDate.of(2026,12,7),25,1,ExperienceLevel.ADVANCED,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,focus,2,priorities,null),
                new Availability(Set.of(1,4),Map.of(1,45,4,45),90),inventory,excluded);
    }
    private Activation a(String code,MuscleGroup group,MuscleRole role,EvidenceLevel level,boolean region){
        return new Activation(code,group,role,level,1,region,true);
    }
    private Variant v(String code,String base,Set<TemplateCapability> requirements,boolean caution,Practicality practicality,Activation... mappings){
        return new Variant(code,code,base,ExerciseCategory.STRENGTH,MovementPattern.HORIZONTAL_PULL,ContractionType.DYNAMIC,
                Laterality.BILATERAL,"REPS",true,caution,practicality,EvidenceLevel.MEDIUM,requirements,List.of(mappings));
    }
    @Test void neverInfersEquipmentOrOverridesExclusions(){
        var back=a("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,false);
        var r=select(context(ProgramGoal.HYPERTROPHY,List.of(MuscleGroup.BACK),Set.of(TemplateCapability.FLOOR_SPACE),Set.of("excluded")),
                List.of(v("unknown","row",null,false,Practicality.COMMON,back),
                v("excluded","row",Set.of(TemplateCapability.FLOOR_SPACE),false,Practicality.COMMON,back),
                v("missing","row",Set.of(TemplateCapability.DUMBBELLS,TemplateCapability.INCLINE_BENCH),false,Practicality.COMMON,back),
                v("ok","row",Set.of(TemplateCapability.FLOOR_SPACE),false,Practicality.COMMON,back)));
        assertEquals(4,r.inspectedVariants());assertEquals(3,r.auditedVariants());assertEquals(1,r.unauditedVariants());
        assertEquals(List.of("ok"),r.rankedCandidates().stream().map(Candidate::code).toList());
        assertTrue(r.reviewedNonEligible().getFirst().reasons().contains(Reason.USER_EXCLUDED));
        assertEquals(List.of(TemplateCapability.DUMBBELLS,TemplateCapability.INCLINE_BENCH),r.reviewedNonEligible().get(1).missing());
        assertFalse(r.completeProgrammeEstablished());
    }
    @Test void cautionAndUncertainPrimaryRequireReviewForAllExperienceLevels(){
        var low=a("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.LOW,false);
        var high=a("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,false);
        var r=select(context(ProgramGoal.HYPERTROPHY,List.of(MuscleGroup.BACK),Set.of(),Set.of()),
                List.of(v("low","row",Set.of(),false,Practicality.COMMON,low),
                v("caution","row",Set.of(),true,Practicality.COMMON,high),
                v("technique","row",Set.of(),false,Practicality.TECHNIQUE_DEPENDENT,high),
                v("no-primary","row",Set.of(),false,Practicality.COMMON,a("lat",MuscleGroup.BACK,MuscleRole.SECONDARY,EvidenceLevel.HIGH,false))));
        assertEquals(4,r.reviewRequiredVariants());assertTrue(r.rankedCandidates().isEmpty());
        assertEquals(List.of(MuscleGroup.BACK),r.prioritiesWithoutReliablePrimaryCandidate());
    }
    @Test void stablePriorityOrderingAndAlternativeFamiliesDoNotDoubleCountMappings(){
        var chest=a("PECTORAL_MIDDLE",MuscleGroup.CHEST,MuscleRole.PRIMARY,EvidenceLevel.MEDIUM,true);
        var upper=a("PECTORAL_UPPER",MuscleGroup.CHEST,MuscleRole.SECONDARY,EvidenceLevel.HIGH,true);
        var back=a("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,false);
        var other=a("visual-only",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,true);
        var c=context(ProgramGoal.HYPERTROPHY,List.of(MuscleGroup.CHEST,MuscleGroup.BACK),Set.of(),Set.of());
        var variants=List.of(v("a","row",Set.of(),false,Practicality.COMMON,back),
                v("z","row",Set.of(),false,Practicality.COMMON,chest,upper,other),
                v("b","row",Set.of(),false,Practicality.COMMON,chest));
        var r=select(c,variants);
        assertEquals(List.of("b","z","a"),r.rankedCandidates().stream().map(Candidate::code).toList());
        assertEquals(List.of(new GroupEvidence(MuscleGroup.CHEST,MuscleRole.PRIMARY,true,true)),r.rankedCandidates().get(1).groups());
        assertEquals(List.of("b","z","a"),r.alternativeFamilies().getFirst().variantCodes());
        assertEquals(r,select(c,variants.reversed()));
    }
    @Test void aerobicFocusCannotClaimACompleteProgramFromStrengthCandidates(){
        var c=context(ProgramGoal.AEROBIC_ENDURANCE,List.of(),Set.of(),Set.of());
        var r=select(c,List.of(v("row","row",Set.of(),false,Practicality.COMMON,
                a("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,false))));
        assertEquals(Fit.SUPPORT,r.rankedCandidates().getFirst().focusFit());
        assertFalse(r.mainExerciseCandidateAvailable());assertFalse(r.completeProgrammeEstablished());
    }
    @Test void incompleteContextCannotBeUsedAsUnrestrictedInventory(){
        var c=context(ProgramGoal.HYPERTROPHY,List.of(),null,Set.of());
        assertThrows(IllegalArgumentException.class,()->select(c,List.of()));
    }
}
