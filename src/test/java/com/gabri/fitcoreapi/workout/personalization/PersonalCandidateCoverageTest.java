package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalExerciseSelection.*;

class PersonalCandidateCoverageTest {
    private PersonalPlanningContext context(ExperienceLevel level,ProgramGoal focus,Set<TemplateCapability> inventory){
        return new PersonalPlanningContext(1L,LocalDate.of(2026,12,7),25,1,level,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,focus,2,List.of(),null),
                new Availability(Set.of(1,4),Map.of(1,45,4,45),90),inventory,Set.of());
    }
    private Variant v(String code,String base,MovementPattern pattern){
        return new Variant(code,code,base,ExerciseCategory.STRENGTH,pattern,ContractionType.DYNAMIC,Laterality.BILATERAL,
                "REPETITIONS",true,false,Practicality.COMMON,EvidenceLevel.MEDIUM,
                PersonalCandidateRequirements.forVariant(code).orElseThrow(),List.of(
                    new Activation("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,1,false,true)));
    }
    @Test void expandedAuditDoesNotChangeBeginnerLibraryAndRequiresExplicitSafetyResources(){
        assertEquals(45,BeginnerTemplateRequirements.reviewedVariantCodes().size());
        assertEquals(29,PersonalCandidateRequirements.additionalCodes().size());
        assertEquals(74,PersonalCandidateRequirements.reviewedCodes().size());
        var code="benchPressBarbellFlatMediumGrip";
        var variant=v(code,"benchPress",MovementPattern.HORIZONTAL_PUSH);
        var all=EnumSet.allOf(TemplateCapability.class);
        var beginner=select(context(ExperienceLevel.BEGINNER,ProgramGoal.HYPERTROPHY,all),List.of(variant));
        assertEquals(Status.REVIEW_REQUIRED,beginner.reviewedNonEligible().getFirst().status());
        var intermediate=select(context(ExperienceLevel.INTERMEDIATE,ProgramGoal.HYPERTROPHY,all),List.of(variant));
        assertEquals(Technique.ADDITIONAL_AUDIT_CONTEXT,intermediate.rankedCandidates().getFirst().technique());
        all.remove(TemplateCapability.BARBELL_BENCH_SUPPORTS_WITH_SAFETIES);
        var blocked=select(context(ExperienceLevel.ADVANCED,ProgramGoal.HYPERTROPHY,all),List.of(variant));
        assertEquals(List.of(TemplateCapability.BARBELL_BENCH_SUPPORTS_WITH_SAFETIES),blocked.reviewedNonEligible().getFirst().missing());
    }
    @Test void coverageCountsBaseExercisesSeparatelyFromVariants(){
        var rows=List.of(v("benchPressDumbbellFlatNeutralGrip","benchPress",MovementPattern.HORIZONTAL_PUSH),
                v("benchPressDumbbellFlatPronatedGrip","benchPress",MovementPattern.HORIZONTAL_PUSH),
                v("chestFlyDumbbellFlat","chestFly",MovementPattern.HORIZONTAL_PUSH));
        var report=PersonalCandidateCoverage.inspect(select(context(ExperienceLevel.INTERMEDIATE,ProgramGoal.HYPERTROPHY,
                EnumSet.allOf(TemplateCapability.class)),rows));
        var row=report.patterns().getFirst();
        assertEquals(3,row.eligibleVariants());assertEquals(2,row.distinctBaseExercises());
        assertEquals(3,report.potentialOverlapGroups().getFirst().variantCodes().size());
        assertTrue(report.patternsWithoutEligibleResistanceCandidate().contains(MovementPattern.HIP_HINGE));
        assertFalse(report.doseCoverageEstablished());
    }
    @Test void cardioRequiresExplicitExclusionsAndNeverInfersOutdoorResources(){
        var c=context(ExperienceLevel.ADVANCED,ProgramGoal.AEROBIC_ENDURANCE,
                Set.of(TemplateCapability.SAFE_WALKING_SURFACE,TemplateCapability.STATIONARY_BIKE,TemplateCapability.TREADMILL));
        var unknown=PersonalCardioSelection.inspect(c,null,List.of());
        assertFalse(unknown.mainCardioCandidateAvailable());
        var r=PersonalCardioSelection.inspect(c,Set.of(Modality.WALK),List.of());
        assertTrue(r.mainCardioCandidateAvailable());
        assertEquals(Status.BLOCKED,r.candidates().getFirst().status());
        assertEquals(Status.ELIGIBLE,r.candidates().getLast().status());
        assertEquals(Status.REVIEW_REQUIRED,r.candidates().get(3).status());
        assertEquals(Status.BLOCKED,r.candidates().get(1).status());
        assertFalse(r.completeProgrammeEstablished());
        assertFalse(PersonalCardioSelection.inspect(c,Set.of(),List.of("legacyCardio")).mainCardioCandidateAvailable());
    }
    @Test void homeAndGymInventoriesHaveDifferentCandidateCoverage(){
        var variants=List.of(v("wallSitBodyweight","wallSit",MovementPattern.SQUAT),
                v("pullUpBodyweightPronatedMediumGrip","pullUp",MovementPattern.VERTICAL_PULL),
                v("frontSquatDumbbellStanding","frontSquat",MovementPattern.SQUAT));
        var home=select(context(ExperienceLevel.INTERMEDIATE,ProgramGoal.HYPERTROPHY,
                Set.of(TemplateCapability.WALL,TemplateCapability.STANDING_SPACE)),variants);
        assertEquals(List.of("wallSitBodyweight"),home.rankedCandidates().stream().map(Candidate::code).toList());
        var gym=select(context(ExperienceLevel.INTERMEDIATE,ProgramGoal.HYPERTROPHY,EnumSet.allOf(TemplateCapability.class)),variants);
        assertEquals(3,gym.eligibleVariants());
    }
}
