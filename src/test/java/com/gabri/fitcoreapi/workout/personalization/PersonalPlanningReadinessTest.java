package com.gabri.fitcoreapi.workout.personalization;

import org.junit.jupiter.api.Test;
import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningReadiness.*;

class PersonalPlanningReadinessTest {
    private final LocalDate date=LocalDate.of(2026,12,6);
    private GoalSnapshot goal(Integer days){
        return new GoalSnapshot(7L,2,GoalType.MUSCLE_GAIN,ProgramGoal.HYPERTROPHY,days,List.of(MuscleGroup.BACK),null);
    }
    private PersonalPlanningContext context(Integer age,ScopeDeclaration scope,GoalSnapshot goal,Availability availability,
            Set<TemplateCapability> inventory,Set<String> excluded){
        return new PersonalPlanningContext(1L,date,age,1,ExperienceLevel.BEGINNER,GuidancePreference.GUIDED,
                scope,goal,availability,inventory,excluded);
    }
    private Availability availability(){return new Availability(Set.of(1,3,5),Map.of(1,30,3,40,5,45),120);}
    @Test void completeInputIsReadyForNextStageNotAWorkoutApproval(){
        var report=inspect(context(25,ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,goal(3),availability(),
                Set.of(TemplateCapability.FLOOR_SPACE),Set.of()));
        assertTrue(report.inputReady());assertTrue(report.issues().isEmpty());
        assertEquals("personal-readiness-v1",report.policyVersion());
    }
    @Test void missingDataIsNotSilentlyDefaulted(){
        var report=inspect(context(null,ScopeDeclaration.NOT_ANSWERED,goal(null),new Availability(Set.of(3,1),Map.of(),null),null,null));
        assertFalse(report.inputReady());
        assertEquals(List.of(Code.AGE_REQUIRED,Code.SCOPE_DECLARATION_REQUIRED,Code.SESSION_TARGET_REQUIRED,
                Code.SESSION_BUDGET_REQUIRED,Code.SESSION_BUDGET_REQUIRED,Code.INVENTORY_REQUIRED,Code.EXCLUSIONS_REQUIRED),
                report.issues().stream().map(Issue::code).toList());
        assertEquals(List.of(1,3),report.issues().stream().filter(i->i.position()!=null).map(Issue::position).toList());
    }
    @Test void explicitEmptyInventoryIsDifferentFromUnknown(){
        var report=inspect(context(25,ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,goal(3),availability(),Set.of(),Set.of()));
        assertTrue(report.inputReady());
        assertEquals(List.of(new Issue(Severity.REVIEW,Code.EMPTY_INVENTORY_REVIEW,null)),report.issues());
    }
    @Test void outOfScopeAndConflictingFrequencyBlock(){
        var report=inspect(context(16,ScopeDeclaration.PROFESSIONAL_REVIEW_NEEDED,goal(4),availability(),Set.of(),Set.of()));
        assertFalse(report.inputReady());
        assertTrue(report.issues().stream().anyMatch(i->i.code()==Code.ADULT_SCOPE_REQUIRED));
        assertTrue(report.issues().stream().anyMatch(i->i.code()==Code.PROFESSIONAL_REVIEW_REQUIRED));
        assertTrue(report.issues().stream().anyMatch(i->i.code()==Code.SESSION_TARGET_EXCEEDS_AVAILABILITY));
    }
    @Test void invalidScheduleAndDuplicatePrioritiesRejected(){
        assertThrows(IllegalArgumentException.class,()->new Availability(Set.of(8),Map.of(),null));
        assertThrows(IllegalArgumentException.class,()->new Availability(Set.of(1),Map.of(2,30),null));
        assertThrows(IllegalArgumentException.class,()->new Availability(Set.of(1),Map.of(1,0),null));
        assertThrows(IllegalArgumentException.class,()->new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,ProgramGoal.HYPERTROPHY,8,List.of(),null));
        assertThrows(IllegalArgumentException.class,()->new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,ProgramGoal.HYPERTROPHY,3,List.of(MuscleGroup.BACK,MuscleGroup.BACK),null));
    }
    @Test void snapshotsAreDefensiveAndPreservePriorityOrder(){
        var days=new HashSet<>(Set.of(1,3));var budgets=new HashMap<>(Map.of(1,30,3,40));
        var a=new Availability(days,budgets,null);days.clear();budgets.clear();
        assertEquals(Set.of(1,3),a.positions());assertEquals(30,a.minutesByPosition().get(1));
        var priorities=new ArrayList<>(List.of(MuscleGroup.GLUTES,MuscleGroup.BACK));
        var g=new GoalSnapshot(1L,1,GoalType.MUSCLE_GAIN,ProgramGoal.HYPERTROPHY,2,priorities,date.minusDays(1));
        priorities.clear();assertEquals(List.of(MuscleGroup.GLUTES,MuscleGroup.BACK),g.priorities());
        assertThrows(UnsupportedOperationException.class,()->g.priorities().clear());
        var report=inspect(context(25,ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,g,a,Set.of(TemplateCapability.DUMBBELLS),Set.of()));
        assertTrue(report.inputReady());assertEquals(Code.TARGET_DATE_EXPIRED,report.issues().getFirst().code());
    }
    @Test void noGoalDoesNotInventTrainingFocus(){
        var input=new PersonalPlanningContext(null,date,25,null,null,null,null,null,null,null,null);
        var report=inspect(input);
        assertFalse(report.inputReady());
        assertTrue(report.issues().stream().anyMatch(i->i.code()==Code.GOAL_REFERENCE_REQUIRED));
        assertTrue(report.issues().stream().anyMatch(i->i.code()==Code.PROFILE_VERSION_REQUIRED));
    }
}
