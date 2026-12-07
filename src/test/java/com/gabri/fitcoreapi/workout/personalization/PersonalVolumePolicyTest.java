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
import static com.gabri.fitcoreapi.workout.personalization.PersonalVolumePolicy.*;

class PersonalVolumePolicyTest {
    private final LocalDate today=LocalDate.of(2026,12,7);
    private PersonalPlanningContext context(ProgramGoal f,ExperienceLevel e,List<MuscleGroup> priorities){
        return new PersonalPlanningContext(1L,today,25,1,e,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,f,3,priorities,null),
                new PersonalPlanningContext.Availability(Set.of(1,3,5,6),Map.of(1,30,3,45,5,60,6,75),150),
                Set.of(TemplateCapability.FLOOR_SPACE),Set.of());
    }
    private PersonalExerciseSelection.Variant variant(String code,MuscleGroup group,MuscleRole role,Activation... extra){
        var rows=new ArrayList<Activation>();rows.add(new Activation(code,group,role,EvidenceLevel.HIGH,1,false,true));rows.addAll(List.of(extra));
        return new PersonalExerciseSelection.Variant(code,code,code,ExerciseCategory.STRENGTH,MovementPattern.HORIZONTAL_PULL,
                ContractionType.DYNAMIC,Laterality.BILATERAL,"REPS",true,false,Practicality.COMMON,EvidenceLevel.HIGH,
                Set.of(TemplateCapability.FLOOR_SPACE),rows);
    }
    private PersonalExerciseSelection.Report pool(PersonalPlanningContext c){
        return PersonalExerciseSelection.select(c,List.of(
                variant("back",MuscleGroup.BACK,MuscleRole.PRIMARY,new Activation("biceps",MuscleGroup.BICEPS,MuscleRole.SECONDARY,EvidenceLevel.HIGH,1,false,true)),
                variant("glutes",MuscleGroup.GLUTES,MuscleRole.PRIMARY),
                variant("chest",MuscleGroup.CHEST,MuscleRole.PRIMARY),
                variant("shoulder",MuscleGroup.SHOULDERS,MuscleRole.PRIMARY)));
    }
    private GroupTarget group(Report r,MuscleGroup g){return r.groups().stream().filter(x->x.group()==g).findFirst().orElseThrow();}
    @Test void priorityChangesPreferencesButNotBudgetOrOtherCoverage(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.INTERMEDIATE,List.of(MuscleGroup.BACK,MuscleGroup.GLUTES,MuscleGroup.CHEST));
        var r=inspect(c,pool(c),null);
        assertEquals(18,r.budget().weeklyCeiling());assertEquals(150,r.budget().availableTimeUpperBoundMinutes());
        assertEquals(new ExposureBand(6,10),group(r,MuscleGroup.BACK).preferredExposure());
        assertEquals(new ExposureBand(6,10),group(r,MuscleGroup.GLUTES).preferredExposure());
        assertEquals(new ExposureBand(4,8),group(r,MuscleGroup.CHEST).preferredExposure());
        assertTrue(r.issues().contains(new Issue(IssueCode.PRIORITY_BONUS_LIMIT,MuscleGroup.CHEST)));
        assertEquals(1,group(r,MuscleGroup.QUADRICEPS).preferredPrimarySets());
        assertFalse(r.allocationEstablished());assertFalse(r.canSave());
    }
    @Test void missingPrimaryIsNotReplacedBySecondaryOrUnknownMappings(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.ADVANCED,List.of(MuscleGroup.BICEPS,MuscleGroup.NECK,MuscleGroup.BACK));
        var r=inspect(c,pool(c),null);
        assertEquals(PersonalVolumePolicy.Availability.RELIABLE_SECONDARY_ONLY,group(r,MuscleGroup.BICEPS).availability());
        assertFalse(group(r,MuscleGroup.BICEPS).priorityBonusApplied());
        assertNull(group(r,MuscleGroup.NECK).preferredExposure());
        assertTrue(group(r,MuscleGroup.BACK).priorityBonusApplied());
        assertTrue(r.issues().contains(new Issue(IssueCode.PRIORITY_WITHOUT_PRIMARY,MuscleGroup.BICEPS)));
        assertTrue(r.issues().contains(new Issue(IssueCode.PRIMARY_COVERAGE_GAP,MuscleGroup.QUADRICEPS)));
    }
    @Test void experienceAloneNeverEscalatesUnknownHistoryBudget(){
        var novice=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.BEGINNER,List.of());
        var advanced=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.ADVANCED,List.of());
        var a=inspect(novice,pool(novice),null);var b=inspect(advanced,pool(advanced),History.endingBefore(today,Map.of()));
        assertEquals(a.budget(),b.budget());
        assertEquals(HistoryStatus.UNKNOWN,b.history().status());
        assertFalse(b.history().completenessEstablished());assertFalse(b.history().toleranceEstablished());
    }
    @Test void fourRecordedWeeksCanOnlyReduceCeilingAndSparseHistoryDoesNotMeanZero(){
        var c=context(ProgramGoal.HYPERTROPHY,ExperienceLevel.INTERMEDIATE,List.of());
        var observed=History.endingBefore(today,Map.of(today.minusDays(28),5L,today.minusDays(21),7L,today.minusDays(14),8L,today.minusDays(7),6L));
        var r=inspect(c,pool(c),observed);
        assertEquals(6L,r.history().meanRecordedSetsFloor());assertEquals(6,r.budget().weeklyCeiling());
        assertTrue(r.issues().contains(new Issue(IssueCode.OBSERVED_BUDGET_REDUCED,null)));
        var sparse=inspect(c,pool(c),History.endingBefore(today,Map.of(today.minusDays(2),2L)));
        assertEquals(HistoryStatus.SPARSE_RECORDS,sparse.history().status());assertNull(sparse.history().meanRecordedSetsFloor());
        assertEquals(18,sparse.budget().weeklyCeiling());
        var high=History.endingBefore(today,Map.of(today.minusDays(28),100L,today.minusDays(21),100L,today.minusDays(14),100L,today.minusDays(7),100L));
        assertEquals(18,inspect(c,pool(c),high).budget().weeklyCeiling());
        assertThrows(IllegalArgumentException.class,()->History.endingBefore(today,Map.of(today,1L)));
    }
    @Test void focusSpecificBudgetsAndNonResistanceFocusRemainDistinct(){
        for(var f:ProgramGoal.values()){
            var c=context(f,ExperienceLevel.BEGINNER,List.of());
            var r=inspect(c,pool(c),null);
            assertFalse(r.canGenerate());assertFalse(r.physiologicalDoseEstablished());
            if(f==ProgramGoal.MOBILITY||f==ProgramGoal.AEROBIC_ENDURANCE){assertNull(r.budget());assertTrue(r.groups().isEmpty());}
            else assertEquals(switch(f){case GENERAL_FITNESS->15;case CONDITIONING->12;default->18;},r.budget().weeklyCeiling());
        }
    }
}
