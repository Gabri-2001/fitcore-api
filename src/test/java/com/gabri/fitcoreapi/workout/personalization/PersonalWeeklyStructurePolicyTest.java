package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalWeeklyStructurePolicy.*;

class PersonalWeeklyStructurePolicyTest {
    private final LocalDate today=LocalDate.of(2026,12,7);
    private PersonalPlanningContext context(ProgramGoal f,int n,Set<Integer> days,List<MuscleGroup> priorities){
        var budgets=new TreeMap<Integer,Integer>();days.forEach(d->budgets.put(d,45));
        return new PersonalPlanningContext(1L,today,25,1,ExperienceLevel.INTERMEDIATE,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,f,n,priorities,null),
                new Availability(days,budgets,180),EnumSet.allOf(TemplateCapability.class),Set.of());
    }
    private PersonalExerciseSelection.Variant variant(String code,MuscleGroup g,MovementPattern pattern){
        return new PersonalExerciseSelection.Variant(code,code,code,ExerciseCategory.STRENGTH,pattern,
                ContractionType.DYNAMIC,Laterality.BILATERAL,"REPETITIONS",true,false,Practicality.COMMON,EvidenceLevel.HIGH,
                PersonalCandidateRequirements.forVariant(code).orElseThrow(),List.of(new Activation(code,g,MuscleRole.PRIMARY,EvidenceLevel.HIGH,1,false,true)));
    }
    private List<PersonalExerciseSelection.Variant> all(){
        return List.of(variant("benchPressDumbbellFlatNeutralGrip",MuscleGroup.CHEST,MovementPattern.HORIZONTAL_PUSH),
                variant("seatedCableRowNeutralGrip",MuscleGroup.BACK,MovementPattern.HORIZONTAL_PULL),
                variant("overheadPressDumbbellSeated",MuscleGroup.SHOULDERS,MovementPattern.VERTICAL_PUSH),
                variant("airSquatBodyweight",MuscleGroup.QUADRICEPS,MovementPattern.SQUAT),
                variant("legCurlMachineSeated",MuscleGroup.HAMSTRINGS,MovementPattern.KNEE_FLEXION),
                variant("gluteBridgeBodyweightFloor",MuscleGroup.GLUTES,MovementPattern.HIP_EXTENSION),
                variant("standingCalfRaiseBodyweight",MuscleGroup.CALVES,MovementPattern.ANKLE_PLANTAR_FLEXION),
                variant("crunchBodyweight",MuscleGroup.CORE,MovementPattern.TRUNK_FLEXION));
    }
    private Report report(PersonalPlanningContext c,List<PersonalExerciseSelection.Variant> rows,PersonalVolumePolicy.History h){
        var pool=PersonalExerciseSelection.select(c,rows);var v=PersonalVolumePolicy.inspect(c,pool,h);
        return inspect(c,pool,v,PersonalPrescriptionPolicy.inspect(c,pool,v));
    }
    @Test void exploresOnlyAvailablePositionsAndAllFourFamilies(){
        var c=context(ProgramGoal.HYPERTROPHY,3,Set.of(1,2,4,6),List.of(MuscleGroup.BACK));
        var r=report(c,all(),null);
        assertEquals(4,r.comparisons().size());assertTrue(r.evaluatedStructures()>4);
        for(var row:r.comparisons()){
            assertEquals(7,row.slots().size());assertEquals(3,row.slots().stream().filter(s->s.dayType()!=WorkoutDayType.REST).count());
            assertTrue(row.slots().stream().filter(s->s.dayType()!=WorkoutDayType.REST).allMatch(Slot::available));
            assertEquals(18,row.maximumResistanceSetsForStructure());assertEquals(135,row.availableTimeUpperBoundMinutes());
        }
        assertNotNull(r.preferredFamily());assertFalse(r.recoveryEstablished());assertFalse(r.allocationEstablished());assertFalse(r.canSave());
        assertEquals(r,report(c,all().reversed(),null));
    }
    @Test void reportsCycleBoundaryAndPotentialRatherThanActualFrequency(){
        var c=context(ProgramGoal.HYPERTROPHY,2,Set.of(1,7),List.of());
        var r=report(c,all(),null);
        var full=r.comparisons().stream().filter(x->x.family()==Family.FULL_BODY).findFirst().orElseThrow();
        var back=full.opportunities().stream().filter(x->x.group()==MuscleGroup.BACK).findFirst().orElseThrow();
        assertEquals(List.of(1,7),back.primaryPositions());
        assertEquals(List.of(new Gap(1,7,6,false),new Gap(7,1,1,true)),back.possiblePrimaryGaps());
        assertTrue(full.potentialOverlaps().stream().anyMatch(x->x.crossesCycleBoundary()&&x.group()==MuscleGroup.BACK));
        assertEquals(1,full.adjacentActivePairs());assertFalse(r.timeFitEstablished());
    }
    @Test void missingCandidateDoesNotProducePreferredFamily(){
        var c=context(ProgramGoal.HYPERTROPHY,3,Set.of(1,3,5),List.of(MuscleGroup.GLUTES));
        var r=report(c,List.of(all().getFirst()),null);
        assertNull(r.preferredFamily());assertTrue(r.comparisons().stream().noneMatch(Comparison::necessaryConditionsMet));
        assertTrue(r.comparisons().stream().allMatch(x->x.baseWithoutPrimaryOpportunity().contains(MuscleGroup.BACK)));
        assertTrue(r.comparisons().stream().allMatch(x->x.prioritiesWithoutPrimaryOpportunity().contains(MuscleGroup.GLUTES)));
    }
    @Test void veryLowRecordedBudgetCannotFillRequestedDays(){
        var c=context(ProgramGoal.HYPERTROPHY,3,Set.of(1,3,5),List.of());
        var h=PersonalVolumePolicy.History.endingBefore(today,Map.of(today.minusDays(28),1L,today.minusDays(21),1L,today.minusDays(14),1L,today.minusDays(7),1L));
        var r=report(c,all(),h);
        assertNull(r.preferredFamily());assertTrue(r.issues().contains(Issue.INSUFFICIENT_WEEKLY_SETS_FOR_REQUESTED_RESISTANCE_DAYS));
    }
    @Test void nonResistanceAndMixedGoalsDoNotPretendToHaveCompleteSchedules(){
        for(var f:List.of(ProgramGoal.MOBILITY,ProgramGoal.AEROBIC_ENDURANCE)){
            var r=report(context(f,3,Set.of(1,3,5),List.of()),all(),null);
            assertTrue(r.comparisons().isEmpty());assertTrue(r.issues().contains(Issue.NON_RESISTANCE_STRUCTURE_DEFERRED));
        }
        var r=report(context(ProgramGoal.GENERAL_FITNESS,3,Set.of(1,3,5),List.of()),all(),null);
        assertTrue(r.issues().contains(Issue.MIXED_MODALITIES_DEFERRED));assertFalse(r.canGenerate());
    }
    @Test void prescriptionReviewOnlyCannotFillPullSlot(){
        var c=context(ProgramGoal.HYPERTROPHY,3,Set.of(1,3,5),List.of(MuscleGroup.BACK));
        var rows=new ArrayList<>(all());rows.removeIf(v->v.code().equals("seatedCableRowNeutralGrip"));
        rows.add(variant("pullUpBodyweightPronatedMediumGrip",MuscleGroup.BACK,MovementPattern.VERTICAL_PULL));
        var r=report(c,rows,null);
        assertNull(r.preferredFamily());
        assertTrue(r.comparisons().stream().flatMap(x->x.slots().stream()).noneMatch(s->s.allowedVariantCodes().contains("pullUpBodyweightPronatedMediumGrip")));
    }
}
