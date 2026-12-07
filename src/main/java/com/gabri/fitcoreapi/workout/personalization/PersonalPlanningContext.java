package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import java.time.LocalDate;
import java.util.*;

/**
 * Internal immutable input boundary for the future personal planner.
 * A server-side adapter will assemble it from owned versioned records in 9B/9C.
 * Not an HTTP DTO, medical assessment, prescription, authorization or persistence model.
 * Null means unknown; an explicitly empty collection means confirmed none.
 */
public record PersonalPlanningContext(Long userId, LocalDate evaluatedOn, Integer age,
        Integer trainingProfileVersion, ExperienceLevel experience, GuidancePreference guidance,
        ScopeDeclaration scope, GoalSnapshot goal, Availability availability,
        Set<TemplateCapability> inventory, Set<String> excludedVariantCodes) {
    public static final String CONTRACT_VERSION="personal-planning-context-v1";

    public enum GuidancePreference { GUIDED, STANDARD, EXPERT }
    public enum ScopeDeclaration { NO_KNOWN_RESTRICTIONS_DECLARED, PROFESSIONAL_REVIEW_NEEDED, NOT_ANSWERED }

    /** Reference and snapshot of the existing goal, not a second goal profile. */
    public record GoalSnapshot(Long id,Integer version,GoalType goalType,ProgramGoal trainingFocus,
            Integer requestedSessions,List<MuscleGroup> priorities,LocalDate targetDate) {
        public GoalSnapshot {
            priorities=priorities==null?null:List.copyOf(priorities);
            if(requestedSessions!=null&&(requestedSessions<1||requestedSessions>7))
                throw new IllegalArgumentException("Requested sessions must be between 1 and 7");
            if(priorities!=null&&new HashSet<>(priorities).size()!=priorities.size())
                throw new IllegalArgumentException("Duplicate muscle priorities");
        }
    }

    /** Relative slots within a seven-day cycle, not calendar weekdays or actual completed sessions. */
    public record Availability(Set<Integer> positions,Map<Integer,Integer> minutesByPosition,Integer weeklyMinutes) {
        public Availability {
            positions=positions==null?null:Set.copyOf(positions);
            minutesByPosition=minutesByPosition==null?null:Map.copyOf(minutesByPosition);
            if(positions!=null&&positions.stream().anyMatch(d->d<1||d>7))
                throw new IllegalArgumentException("Invalid relative position");
            var declaredPositions=positions;
            if(minutesByPosition!=null&&minutesByPosition.entrySet().stream().anyMatch(e->
                    e.getKey()<1||e.getKey()>7||e.getValue()<1||e.getValue()>1440
                    ||declaredPositions!=null&&!declaredPositions.contains(e.getKey())))
                throw new IllegalArgumentException("Invalid or unavailable session budget");
            if(weeklyMinutes!=null&&(weeklyMinutes<1||weeklyMinutes>10080))
                throw new IllegalArgumentException("Invalid weekly budget");
        }
    }

    public PersonalPlanningContext {
        Objects.requireNonNull(evaluatedOn,"Explicit evaluation date required");
        if(age!=null&&(age<0||age>130))throw new IllegalArgumentException("Invalid age");
        if(trainingProfileVersion!=null&&trainingProfileVersion<1)
            throw new IllegalArgumentException("Invalid training profile version");
        inventory=inventory==null?null:Set.copyOf(inventory);
        excludedVariantCodes=excludedVariantCodes==null?null:Set.copyOf(excludedVariantCodes);
        if(excludedVariantCodes!=null&&excludedVariantCodes.stream().anyMatch(c->c.isBlank()||c.length()>200))
            throw new IllegalArgumentException("Invalid excluded variant code");
    }
}
