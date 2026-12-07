package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription.*;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPrescriptionPolicy.*;

class PersonalPrescriptionPolicyTest {
    private final LocalDate today=LocalDate.of(2026,12,7);
    private PersonalPlanningContext context(ProgramGoal f,ExperienceLevel e){
        return new PersonalPlanningContext(1L,today,25,1,e,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,f,3,List.of(),null),
                new Availability(Set.of(1,3,5),Map.of(1,45,3,45,5,45),135),EnumSet.allOf(TemplateCapability.class),Set.of());
    }
    private PersonalExerciseSelection.Variant variant(String code,ExerciseCategory category,MovementPattern pattern,Laterality side,ContractionType contraction,String unit){
        return new PersonalExerciseSelection.Variant(code,code,code,category,pattern,contraction,side,unit,true,false,
                Practicality.COMMON,EvidenceLevel.HIGH,PersonalCandidateRequirements.forVariant(code).orElseThrow(),
                List.of(new Activation("lat",MuscleGroup.BACK,MuscleRole.PRIMARY,EvidenceLevel.HIGH,1,false,true)));
    }
    private PersonalExerciseSelection.Variant press(){return variant("benchPressDumbbellFlatNeutralGrip",ExerciseCategory.STRENGTH,MovementPattern.HORIZONTAL_PUSH,Laterality.BILATERAL,ContractionType.DYNAMIC,"REPETITIONS");}
    private Report report(PersonalPlanningContext c,PersonalVolumePolicy.History h,PersonalExerciseSelection.Variant... variants){
        var pool=PersonalExerciseSelection.select(c,List.of(variants));
        return inspect(c,pool,PersonalVolumePolicy.inspect(c,pool,h));
    }
    private Option row(Report r,String code){return r.options().stream().filter(o->o.variantCode().equals(code)).findFirst().orElseThrow();}
    @Test void differentiatedRangesEffortAndRestWithoutInventedLoad(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.BEGINNER);
        var fly=variant("chestFlyDumbbellFlat",ExerciseCategory.STRENGTH,MovementPattern.HORIZONTAL_PUSH,Laterality.BILATERAL,ContractionType.DYNAMIC,"REPETITIONS");
        var r=report(c,null,press(),fly);
        var p=row(r,press().code());var f=row(r,fly.code());
        assertEquals(Function.COMPOUND,p.function());assertEquals(new Band(8,12),p.target());
        assertEquals(Function.ACCESSORY,f.function());assertEquals(new Band(10,15),f.target());
        assertEquals(150,p.restSeconds());assertEquals(90,f.restSeconds());assertEquals(3,p.rirMin());
        assertNull(p.targetLoadKg());assertNull(f.targetLoadKg());
        assertFalse(r.allocationEstablished());assertFalse(r.timeFitEstablished());assertFalse(r.canSave());
    }
    @Test void strengthAndExperienceAffectRepOptionsNotSetCeiling(){
        var novice=report(context(ProgramGoal.GENERAL_STRENGTH,ExperienceLevel.BEGINNER),null,press()).options().getFirst();
        var advanced=report(context(ProgramGoal.GENERAL_STRENGTH,ExperienceLevel.ADVANCED),null,press()).options().getFirst();
        assertEquals(new Band(8,12),novice.target());assertEquals(new Band(6,10),advanced.target());
        assertEquals(novice.sets(),advanced.sets());assertEquals(180,advanced.restSeconds());assertEquals(2,advanced.rirMin());
    }
    @Test void pairedIsometricAndAlternatingCountOnlyOnceAndUseExistingTiming(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.INTERMEDIATE);
        var plank=variant("sidePlankBodyweightKneeBent",ExerciseCategory.CORE,MovementPattern.ANTI_LATERAL_FLEXION,Laterality.UNILATERAL,ContractionType.ISOMETRIC,"SECONDS");
        var dead=variant("deadBugBodyweightAlternating",ExerciseCategory.CORE,MovementPattern.ANTI_EXTENSION,Laterality.ALTERNATING,ContractionType.DYNAMIC,"REPETITIONS");
        var r=report(c,null,plank,dead);
        var p=row(r,plank.code());assertEquals(CountingMode.PER_SIDE,p.countingMode());assertNull(p.rirMin());assertEquals(Unit.SECONDS,p.unit());
        assertEquals(1,p.withAllocatedSets(1).getSets());
        assertEquals(30,SessionDurationEstimator.estimate(List.of(p.timing(1)),List.of(),0).seconds().min());
        var d=row(r,dead.code());assertEquals(CountingMode.PER_SIDE,d.countingMode());assertEquals(new Band(6,8),d.target());
        assertEquals(108,SessionDurationEstimator.estimate(List.of(d.timing(2)),List.of(),0).seconds().min());
        assertThrows(IllegalArgumentException.class,()->p.withAllocatedSets(2));
    }
    @Test void exactIsoLateralTemplateUsesTotalAndUnreviewedSideIsNotGuessed(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.INTERMEDIATE);
        var machine=variant("machineRowSelectorisedNeutralMediumGrip",ExerciseCategory.STRENGTH,MovementPattern.HORIZONTAL_PULL,Laterality.ISO_LATERAL,ContractionType.DYNAMIC,"REPETITIONS");
        var ambiguous=variant("hammerCurlDumbbellSeated",ExerciseCategory.STRENGTH,MovementPattern.ELBOW_FLEXION,Laterality.ALTERNATING,ContractionType.DYNAMIC,"REPETITIONS");
        var r=report(c,null,machine,ambiguous);
        assertEquals(CountingMode.TOTAL,row(r,machine.code()).countingMode());
        assertEquals(Status.REVIEW_REQUIRED,row(r,ambiguous.code()).status());
        assertNull(row(r,ambiguous.code()).target());
    }
    @Test void invalidUnitsAndUnconfirmedBodyweightCapacityFailClosed(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.INTERMEDIATE);
        var pull=variant("pullUpBodyweightPronatedMediumGrip",ExerciseCategory.STRENGTH,MovementPattern.VERTICAL_PULL,Laterality.BILATERAL,ContractionType.DYNAMIC,"REPETITIONS");
        var bad=variant("plankBodyweightFront",ExerciseCategory.CORE,MovementPattern.ANTI_EXTENSION,Laterality.BILATERAL,ContractionType.ISOMETRIC,"REPETITIONS");
        var r=report(c,null,pull,bad);
        assertEquals(List.of(Reason.CAPACITY_CONFIRMATION_REQUIRED),row(r,pull.code()).reasons());
        assertEquals(List.of(Reason.UNIT_OR_CONTRACTION_UNREVIEWED),row(r,bad.code()).reasons());assertEquals(0,r.availableOptions());
    }
    @Test void historyClipsOccurrenceAndOtherModalitiesAreDeferred(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.ADVANCED);
        var history=PersonalVolumePolicy.History.endingBefore(today,Map.of(today.minusDays(28),1L,today.minusDays(21),1L,today.minusDays(14),1L,today.minusDays(7),1L));
        var option=report(c,history,press()).options().getFirst();
        assertEquals(new Band(1,1),option.sets());
        assertThrows(IllegalArgumentException.class,()->option.withAllocatedSets(2));
        var aerobic=report(context(ProgramGoal.AEROBIC_ENDURANCE,ExperienceLevel.BEGINNER),null,press());
        assertEquals(Status.DEFERRED,aerobic.options().getFirst().status());assertFalse(aerobic.canGenerate());
        var mobility=variant("shoulderArmCirclesBodyweightStanding",ExerciseCategory.MOBILITY,MovementPattern.SHOULDER_CIRCUMDUCTION,Laterality.BILATERAL,ContractionType.DYNAMIC,"REPETITIONS");
        assertEquals(Status.DEFERRED,report(context(ProgramGoal.MOBILITY,ExperienceLevel.BEGINNER),null,mobility).options().getFirst().status());
    }
}
