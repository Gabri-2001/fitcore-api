package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.*;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription.*;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator.*;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Range;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalTimeFitPolicy.*;

class PersonalTimeFitPolicyTest {
    private PersonalPlanningContext context(ProgramGoal f,int daily,Integer weekly){
        return new PersonalPlanningContext(1L,LocalDate.of(2026,12,7),25,1,ExperienceLevel.INTERMEDIATE,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MAINTENANCE,f,2,List.of(),null),
                new Availability(Set.of(1,4),Map.of(1,daily,4,daily),weekly),EnumSet.allOf(TemplateCapability.class),Set.of());
    }
    private PersonalExerciseSelection.Variant variant(String code,String base,ExerciseCategory category,Laterality side,MovementPattern pattern){
        return new PersonalExerciseSelection.Variant(code,code,base,category,pattern,ContractionType.DYNAMIC,side,"REPETITIONS",true,false,
                Practicality.COMMON,EvidenceLevel.HIGH,PersonalCandidateRequirements.forVariant(code).orElseThrow(),
                category==ExerciseCategory.MOBILITY?List.of():List.of(new Activation("quad",MuscleGroup.QUADRICEPS,MuscleRole.PRIMARY,EvidenceLevel.HIGH,1,false,true)));
    }
    private static final String SQUAT="airSquatBodyweight",MOB="shoulderArmCirclesBodyweightStanding";
    private Report report(PersonalPlanningContext c,String family,List<DayChoice> days,Set<Modality> excluded){
        var rows=List.of(variant(SQUAT,"squat",ExerciseCategory.STRENGTH,Laterality.BILATERAL,MovementPattern.SQUAT),
                variant(MOB,"circles",ExerciseCategory.MOBILITY,Laterality.BILATERAL,MovementPattern.SHOULDER_CIRCUMDUCTION));
        var pool=PersonalExerciseSelection.select(c,rows);var v=PersonalVolumePolicy.inspect(c,pool,null);
        var p=PersonalPrescriptionPolicy.inspect(c,pool,v);var w=PersonalWeeklyStructurePolicy.inspect(c,pool,v,p);
        var m=PersonalCardioMobilityPolicy.inspect(c,pool,PersonalCardioSelection.inspect(c,excluded,List.of()));
        var mixed=PersonalMixedStructurePolicy.inspect(c,v,w,m);
        return inspect(c,pool,v,p,w,m,mixed,family,days);
    }
    private DayChoice cardio(int position){return new DayChoice(position,List.of(),List.of(),Modality.WALK);}
    private DayChoice resistance(int position){return new DayChoice(position,List.of(new ResistanceChoice(SQUAT,2)),List.of(MOB),null);}
    @Test void timeClassificationIncludesExactBoundaries(){
        assertEquals(Fit.WITHIN_ESTIMATE,classify(new Range(100,120),2));
        assertEquals(Fit.UPPER_RANGE_EXCEEDS,classify(new Range(120,121),2));
        assertEquals(Fit.MINIMUM_EXCEEDS,classify(new Range(121,130),2));
        assertEquals(Fit.NO_LIMIT,classify(new Range(121,130),null));
    }
    @Test void timingCountsBothSidesRestsTransitionsAndPreparationWithoutDoubleCounting(){
        var e=new ExerciseTiming(2,Unit.REPETITIONS,6,8,CountingMode.PER_SIDE,150,RestCategory.COMPOUND,null);
        var m=new ExerciseTiming(1,Unit.REPETITIONS,6,8,CountingMode.PER_SIDE,30,RestCategory.GENERAL,null);
        var c=new PersonalCardioMobilityPolicy.CardioOption(Modality.WALK,PersonalExerciseSelection.Fit.MAIN,List.of(
                new PersonalCardioMobilityPolicy.Block(Phase.WARM_UP,Intensity.EASY,300,300,"easy"),
                new PersonalCardioMobilityPolicy.Block(Phase.MAIN,Intensity.MODERATE,600,1200,"main"),
                new PersonalCardioMobilityPolicy.Block(Phase.COOL_DOWN,Intensity.EASY,300,300,"easy")));
        var d=measure(List.of(e),List.of(m),c);
        assertEquals(new Range(1452,2202),d.exerciseAndCardioSeconds());
        assertEquals(new Range(300,600),d.resistancePreparationReserveSeconds());
        assertEquals(new Range(30,60),d.cardioTransitionSeconds());
        assertEquals(new Range(1782,2862),d.totalSeconds());
        assertEquals(new Range(1200,1800),measure(List.of(),List.of(),c).totalSeconds());
    }
    @Test void dailyFitDoesNotHideWeeklyOverrun(){
        var r=report(context(ProgramGoal.AEROBIC_ENDURANCE,30,39),"AEROBIC_ONLY",List.of(cardio(1),cardio(4)),Set.of());
        assertTrue(r.days().stream().allMatch(d->d.fit()==Fit.WITHIN_ESTIMATE));
        assertEquals(new Range(2400,3600),r.weeklySeconds());assertEquals(Fit.MINIMUM_EXCEEDS,r.weeklyFit());
        assertFalse(r.withinEstimatedLimits());assertFalse(r.canSave());assertTrue(r.adjustments().isEmpty());
    }
    @Test void adjustmentsAreIndependentAndDoNotAlterOriginalPrescriptions(){
        var r=report(context(ProgramGoal.HYPERTROPHY,5,null),"FULL_BODY",List.of(resistance(1),resistance(4)),Set.of());
        assertEquals(4,r.resistanceSets());assertEquals(Fit.MINIMUM_EXCEEDS,r.days().getFirst().fit());
        assertEquals(Fit.NO_LIMIT,r.weeklyFit());assertEquals(4,r.adjustments().size());
        var a=r.adjustments().getFirst();assertEquals(AdjustmentKind.REDUCE_ONE_RESISTANCE_SET,a.kind());
        assertEquals(1,a.proposedSets());assertEquals(166,a.savedMinimumEstimateSeconds());assertEquals(198,a.savedMaximumEstimateSeconds());
        assertTrue(a.requiresRevalidation());assertFalse(r.fullPlanValidated());assertFalse(r.canGenerate());
        assertEquals(r,report(context(ProgramGoal.HYPERTROPHY,5,null),"FULL_BODY",List.of(resistance(4),resistance(1)),Set.of()));
    }
    @Test void rejectsExcludedModalitiesMissingOrDuplicateDaysAndDuplicateExercises(){
        var c=context(ProgramGoal.AEROBIC_ENDURANCE,45,90);
        assertThrows(IllegalArgumentException.class,()->report(c,"AEROBIC_ONLY",List.of(cardio(1),cardio(4)),Set.of(Modality.WALK)));
        assertThrows(IllegalArgumentException.class,()->report(c,"AEROBIC_ONLY",List.of(cardio(1),cardio(1)),Set.of()));
        assertThrows(IllegalArgumentException.class,()->report(c,"AEROBIC_ONLY",List.of(cardio(1),cardio(7)),Set.of()));
        var h=context(ProgramGoal.HYPERTROPHY,45,90);
        var duplicate=new DayChoice(1,List.of(new ResistanceChoice(SQUAT,1),new ResistanceChoice(SQUAT,1)),List.of(),null);
        assertThrows(IllegalArgumentException.class,()->report(h,"FULL_BODY",List.of(duplicate,resistance(4)),Set.of()));
    }
    @Test void requiredMobilityAndCardioAreNotRemovedToFit(){
        var c=context(ProgramGoal.MOBILITY,1,1);
        var r=report(c,"MOBILITY_ONLY",List.of(new DayChoice(1,List.of(),List.of(MOB),null),
                new DayChoice(4,List.of(),List.of(MOB),null)),Set.of());
        assertEquals(Fit.UPPER_RANGE_EXCEEDS,r.weeklyFit());assertTrue(r.adjustments().isEmpty());
        assertThrows(IllegalArgumentException.class,()->report(c,"MOBILITY_ONLY",
                List.of(new DayChoice(1,List.of(),List.of(),null),new DayChoice(4,List.of(),List.of(MOB),null)),Set.of()));
    }
}
