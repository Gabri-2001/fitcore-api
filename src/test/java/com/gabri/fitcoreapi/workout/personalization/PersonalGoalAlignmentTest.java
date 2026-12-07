package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalGoalAlignment.*;

class PersonalGoalAlignmentTest {
    private final LocalDate today=LocalDate.of(2026,12,7);
    private BigDecimal n(String v){return new BigDecimal(v);}
    private PersonalPlanningContext ctx(GoalType type,ProgramGoal focus,LocalDate date){
        return new PersonalPlanningContext(1L,today,25,2,ExperienceLevel.INTERMEDIATE,GuidancePreference.GUIDED,
                ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,new GoalSnapshot(3L,1,type,focus,2,List.of(MuscleGroup.BACK,MuscleGroup.GLUTES),date),
                new Availability(Set.of(1,3,5),Map.of(1,30,3,45,5,60),90),Set.of(),Set.of());
    }
    @Test void arithmeticUsesDatedBaselinesAndDoesNotPredictOutcome(){
        var r=assess(ctx(GoalType.MUSCLE_GAIN,ProgramGoal.HYPERTROPHY,today.plusDays(28)),
                new Targets(n("90"),null,n("40"),today),
                Map.of(Metric.WEIGHT_KG,new Measurement(1L,today.minusDays(2),n("88")),
                        Metric.MUSCLE_MASS_KG,new Measurement(2L,today.minusDays(7),n("39"))));
        assertEquals(28L,r.daysUntilTarget());assertEquals(n("2"),r.metrics().getFirst().difference());
        assertEquals(n("0.500"),r.metrics().getFirst().requiredChangePerWeek());
        assertEquals(n("0.250"),r.metrics().get(1).requiredChangePerWeek());
        assertEquals(90,r.capacity().maximumBudgetForRequestedSessionsMinutes());
        assertEquals(List.of(MuscleGroup.BACK,MuscleGroup.GLUTES),r.priorities());
        assertTrue(r.structuralChecksPassed());assertFalse(r.outcomeFeasibilityEstablished());
    }
    @Test void futureMeasurementAndMissingDataDoNotBecomeZero(){
        var r=assess(ctx(GoalType.FAT_LOSS,ProgramGoal.GENERAL_FITNESS,today.plusDays(14)),
                new Targets(n("80"),n("20"),null,today),
                Map.of(Metric.WEIGHT_KG,new Measurement(1L,today.plusDays(1),n("90"))));
        assertNull(r.metrics().getFirst().difference());assertNull(r.metrics().get(1).requiredChangePerWeek());
        assertEquals(List.of(Code.BASELINE_INVALID,Code.BASELINE_REQUIRED),r.issues().stream().map(Issue::code).toList());
    }
    @Test void incoherentTargetsBlockButExpiredDatesOnlyReview(){
        var r=assess(ctx(GoalType.MUSCLE_GAIN,ProgramGoal.HYPERTROPHY,today.minusDays(1)),
                new Targets(n("70"),n("101"),n("80"),today),Map.of());
        assertFalse(r.structuralChecksPassed());assertEquals(TimelineStatus.EXPIRED,r.timelineStatus());
        assertTrue(r.issues().stream().anyMatch(i->i.code()==Code.TARGET_MUSCLE_EXCEEDS_WEIGHT));
        assertTrue(r.issues().stream().anyMatch(i->i.code()==Code.INVALID_BODY_TARGET));
        assertTrue(r.metrics().stream().allMatch(g->g.requiredChangePerWeek()==null));
    }
    @Test void focusMismatchDoesNotOverrideExplicitChoice(){
        var c=ctx(GoalType.MUSCLE_GAIN,ProgramGoal.MOBILITY,null);
        var r=assess(c,null,Map.of());
        assertEquals(ProgramGoal.MOBILITY,c.goal().trainingFocus());
        assertEquals(List.of(Code.FOCUS_ALIGNMENT_REVIEW,Code.MUSCLE_PRIORITIES_WITH_NON_STRENGTH_FOCUS),r.issues().stream().map(Issue::code).toList());
        assertTrue(r.structuralChecksPassed());assertFalse(r.outcomeFeasibilityEstablished());
        for(var type:GoalType.values())assertFalse(options(type).isEmpty());
    }
    @Test void sameDayGapAndFutureGoalAreNotAValidForecast(){
        var r=assess(ctx(GoalType.MAINTENANCE,ProgramGoal.GENERAL_FITNESS,today),
                new Targets(n("80"),null,null,today.plusDays(1)),
                Map.of(Metric.WEIGHT_KG,new Measurement(1L,today,n("81"))));
        assertFalse(r.structuralChecksPassed());assertNull(r.metrics().getFirst().requiredChangePerWeek());
        assertTrue(r.issues().stream().anyMatch(i->i.code()==Code.GOAL_NOT_YET_EFFECTIVE));
        assertTrue(r.issues().stream().anyMatch(i->i.code()==Code.TARGET_DATE_REACHED_WITH_GAP));
    }
}
