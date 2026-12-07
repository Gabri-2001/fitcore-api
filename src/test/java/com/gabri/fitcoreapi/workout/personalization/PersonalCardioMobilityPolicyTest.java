package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.*;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;

class PersonalCardioMobilityPolicyTest {
    private PersonalPlanningContext context(ProgramGoal focus,int n,Set<Integer> days,Set<String> excluded){
        var budgets=new TreeMap<Integer,Integer>();days.forEach(d->budgets.put(d,45));
        return new PersonalPlanningContext(1L,LocalDate.of(2026,12,7),25,1,ExperienceLevel.INTERMEDIATE,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MAINTENANCE,focus,n,List.of(),null),
                new Availability(days,budgets,90),EnumSet.allOf(TemplateCapability.class),excluded);
    }
    private PersonalExerciseSelection.Variant mobility(String code,Laterality side){
        return new PersonalExerciseSelection.Variant(code,code,code,ExerciseCategory.MOBILITY,MovementPattern.SHOULDER_CIRCUMDUCTION,
                ContractionType.DYNAMIC,side,"REPETITIONS",true,false,Practicality.COMMON,EvidenceLevel.HIGH,
                PersonalCandidateRequirements.forVariant(code).orElseThrow(),List.of());
    }
    private PersonalExerciseSelection.Variant squat(){
        var code="airSquatBodyweight";
        return new PersonalExerciseSelection.Variant(code,code,code,ExerciseCategory.STRENGTH,MovementPattern.SQUAT,
                ContractionType.DYNAMIC,Laterality.BILATERAL,"REPETITIONS",true,false,Practicality.COMMON,EvidenceLevel.HIGH,
                PersonalCandidateRequirements.forVariant(code).orElseThrow(),List.of(new Activation("quad",MuscleGroup.QUADRICEPS,MuscleRole.PRIMARY,EvidenceLevel.HIGH,1,false,true)));
    }
    private PersonalCardioMobilityPolicy.Report options(PersonalPlanningContext c,List<PersonalExerciseSelection.Variant> rows,Set<Modality> excluded,List<String> unresolved){
        return PersonalCardioMobilityPolicy.inspect(c,PersonalExerciseSelection.select(c,rows),PersonalCardioSelection.inspect(c,excluded,unresolved));
    }
    private PersonalMixedStructurePolicy.Report mixed(PersonalPlanningContext c,List<PersonalExerciseSelection.Variant> rows,Set<Modality> excluded){
        var pool=PersonalExerciseSelection.select(c,rows);var v=PersonalVolumePolicy.inspect(c,pool,null);
        var p=PersonalPrescriptionPolicy.inspect(c,pool,v);var w=PersonalWeeklyStructurePolicy.inspect(c,pool,v,p);
        return PersonalMixedStructurePolicy.inspect(c,v,w,options(c,rows,excluded,List.of()));
    }
    @Test void cardioKeepsPhasesSeparateAndNoInventedDistance(){
        var c=context(ProgramGoal.AEROBIC_ENDURANCE,2,Set.of(1,4),Set.of());
        var r=options(c,List.of(),Set.of(),List.of());assertEquals(2,r.cardio().size());
        var walk=r.cardio().getFirst();assertEquals(Modality.WALK,walk.modality());
        assertEquals(List.of(Phase.WARM_UP,Phase.MAIN,Phase.COOL_DOWN),walk.blocks().stream().map(PersonalCardioMobilityPolicy.Block::phase).toList());
        assertEquals(1200,walk.minimumSeconds());assertEquals(1800,walk.maximumSeconds());
        assertEquals(1200,SessionDurationEstimator.estimate(List.of(),walk.doses(1),0).seconds().min());
        for(var b:walk.blocks()){assertNull(b.prescription(walk.modality()).getTargetDistanceMeters());assertNotEquals(Intensity.VIGOROUS,b.intensity());}
        assertFalse(r.canSave());
    }
    @Test void unknownAndLegacyExclusionsCannotBeBypassed(){
        var c=context(ProgramGoal.AEROBIC_ENDURANCE,2,Set.of(1,4),Set.of());
        assertTrue(options(c,List.of(),null,List.of()).cardio().isEmpty());
        assertTrue(options(c,List.of(),Set.of(),List.of("legacy")).cardio().isEmpty());
        assertEquals(List.of(Modality.STATIONARY_BIKE),options(c,List.of(),Set.of(Modality.WALK),List.of()).cardio().stream().map(PersonalCardioMobilityPolicy.CardioOption::modality).toList());
    }
    @Test void mobilityUsesExactCountingAndNoRir(){
        var c=context(ProgramGoal.MOBILITY,2,Set.of(1,4),Set.of("hipRotation9090BodyweightSeated"));
        var r=options(c,List.of(mobility("shoulderArmCirclesBodyweightStanding",Laterality.BILATERAL),
                mobility("thoracicRotationBodyweightSideLying",Laterality.UNILATERAL),
                mobility("hipRotation9090BodyweightSeated",Laterality.ALTERNATING),
                mobility("ankleDorsiflexionMobilityBodyweightWall",Laterality.BILATERAL)),Set.of(),List.of());
        assertTrue(r.cardio().isEmpty());assertEquals(2,r.mobility().size());
        assertEquals(List.of("ankleDorsiflexionMobilityBodyweightWall"),r.mobilityMetadataReviewCodes());
        var a=r.mobility().getFirst();assertEquals(CountingMode.TOTAL,a.countingMode());
        var b=r.mobility().getLast();assertEquals(CountingMode.PER_SIDE,b.countingMode());
        assertNull(b.prescription().getTargetRirMin());assertEquals(24,SessionDurationEstimator.estimate(List.of(b.timing()),List.of(),0).seconds().min());
    }
    @Test void limitedEvidenceExceptionIsOnlyForExactReviewedMobilityMetadata(){
        var c=context(ProgramGoal.MOBILITY,1,Set.of(1),Set.of());
        var v=mobility("shoulderArmCirclesBodyweightStanding",Laterality.BILATERAL);
        var low=new PersonalExerciseSelection.Variant(v.code(),v.name(),v.exerciseCode(),v.category(),v.pattern(),
                v.contraction(),v.laterality(),v.defaultUnit(),true,false,Practicality.COMMON,EvidenceLevel.LOW,v.requirements(),List.of());
        var r=options(c,List.of(low),Set.of(),List.of());
        assertEquals(1,r.mobility().size());assertTrue(r.mobility().getFirst().focusEvidenceLimited());
        assertTrue(r.issues().contains(PersonalCardioMobilityPolicy.Issue.MOBILITY_FOCUS_EVIDENCE_LIMITED));
        var wrong=new PersonalExerciseSelection.Variant(v.code(),v.name(),v.exerciseCode(),v.category(),v.pattern(),
                v.contraction(),Laterality.UNILATERAL,v.defaultUnit(),true,false,Practicality.COMMON,EvidenceLevel.LOW,v.requirements(),List.of());
        assertTrue(options(c,List.of(wrong),Set.of(),List.of()).mobility().isEmpty());
        var caution=new PersonalExerciseSelection.Variant(v.code(),v.name(),v.exerciseCode(),v.category(),v.pattern(),
                v.contraction(),v.laterality(),v.defaultUnit(),true,true,Practicality.COMMON,EvidenceLevel.LOW,v.requirements(),List.of());
        assertTrue(options(c,List.of(caution),Set.of(),List.of()).mobility().isEmpty());
        var strength=squat();
        var lowStrength=new PersonalExerciseSelection.Variant(strength.code(),strength.name(),strength.exerciseCode(),strength.category(),strength.pattern(),
                strength.contraction(),strength.laterality(),strength.defaultUnit(),true,false,Practicality.COMMON,EvidenceLevel.LOW,strength.requirements(),strength.activations());
        var h=context(ProgramGoal.HYPERTROPHY,1,Set.of(1),Set.of());
        assertTrue(PersonalExerciseSelection.select(h,List.of(lowStrength)).rankedCandidates().isEmpty());
    }
    @Test void pureAerobicAndMobilitySkeletonsRespectAvailability(){
        var c=context(ProgramGoal.AEROBIC_ENDURANCE,2,Set.of(1,7),Set.of());var a=mixed(c,List.of(),Set.of());
        var row=a.comparisons().getFirst();assertEquals(PersonalMixedStructurePolicy.Family.AEROBIC_ONLY,row.family());
        assertEquals(2,row.cardioDays());assertEquals(0,row.resistanceSetCeiling());assertTrue(row.necessaryConditionsMet());
        assertFalse(a.timeFitEstablished());assertFalse(a.recoveryEstablished());
        var m=context(ProgramGoal.MOBILITY,2,Set.of(1,7),Set.of());
        var b=mixed(m,List.of(mobility("shoulderArmCirclesBodyweightStanding",Laterality.BILATERAL)),Set.of()).comparisons().getFirst();
        assertEquals(2,b.mobilityDays());assertEquals(0,b.cardioDays());assertTrue(b.necessaryConditionsMet());
    }
    @Test void mixedSkeletonsRecomputeSetCapacityAndFlagPotentialBoundaryOverlap(){
        var c=context(ProgramGoal.GENERAL_FITNESS,2,Set.of(1,7),Set.of());
        var r=mixed(c,List.of(squat()),Set.of());
        assertEquals(2,r.comparisons().size());
        var separate=r.comparisons().stream().filter(x->x.family()==PersonalMixedStructurePolicy.Family.SEPARATE_CARDIO).findFirst().orElseThrow();
        assertEquals(1,separate.resistanceDays());assertEquals(5,separate.resistanceSetCeiling());
        assertTrue(separate.potentialLowerBodyCardioOverlaps().stream().anyMatch(PersonalMixedStructurePolicy.PotentialOverlap::crossesCycleBoundary));
        var same=r.comparisons().stream().filter(x->x.family()==PersonalMixedStructurePolicy.Family.CONCURRENT_CARDIO).findFirst().orElseThrow();
        assertEquals(2,same.resistanceDays());assertEquals(10,same.resistanceSetCeiling());
        assertTrue(same.potentialLowerBodyCardioOverlaps().stream().anyMatch(PersonalMixedStructurePolicy.PotentialOverlap::sameDay));
        assertFalse(separate.necessaryConditionsMet());assertFalse(r.canGenerate());
        assertEquals(r,mixed(c,List.of(squat()),Set.of()));
    }
    @Test void blockedModalitiesRemainExplicitAndNoAdditionalDaysAreInserted(){
        var c=context(ProgramGoal.GENERAL_FITNESS,1,Set.of(4),Set.of());
        var row=mixed(c,List.of(squat()),Set.of(Modality.WALK,Modality.STATIONARY_BIKE)).comparisons().getFirst();
        assertEquals(PersonalMixedStructurePolicy.Family.CONCURRENT_CARDIO,row.family());
        assertEquals(1,row.slots().stream().filter(s->s.dayType()!=WorkoutDayType.REST).count());
        assertTrue(row.issues().contains(PersonalMixedStructurePolicy.Issue.NO_CARDIO_OPTION));assertFalse(row.necessaryConditionsMet());
    }
}
