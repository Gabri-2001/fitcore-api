package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import java.util.*;

/** Deterministic prerequisite report only. No exercise choice or training-dose policy in phase 9A. */
public final class PersonalPlanningReadiness {
    private PersonalPlanningReadiness(){}
    public static final String POLICY_VERSION="personal-readiness-v1";
    public enum Severity { BLOCKER, REVIEW }
    public enum Code {
        USER_REFERENCE_REQUIRED, AGE_REQUIRED, ADULT_SCOPE_REQUIRED, PROFILE_VERSION_REQUIRED,
        EXPERIENCE_REQUIRED, SCOPE_DECLARATION_REQUIRED, PROFESSIONAL_REVIEW_REQUIRED,
        GOAL_REFERENCE_REQUIRED, GOAL_TYPE_REQUIRED, TRAINING_FOCUS_REQUIRED, SESSION_TARGET_REQUIRED,
        PRIORITIES_REQUIRED, GENERAL_REGION_PRIORITY_REVIEW, TARGET_DATE_EXPIRED,
        AVAILABILITY_REQUIRED, NO_AVAILABLE_POSITIONS, SESSION_TARGET_EXCEEDS_AVAILABILITY,
        SESSION_BUDGET_REQUIRED, INVENTORY_REQUIRED, EMPTY_INVENTORY_REVIEW,
        EXCLUSIONS_REQUIRED, GUIDANCE_NOT_SPECIFIED
    }
    public record Issue(Severity severity,Code code,Integer position){}
    public record Report(String contractVersion,String policyVersion,boolean inputReady,List<Issue> issues) {
        public Report { issues=List.copyOf(issues); }
    }

    public static Report inspect(PersonalPlanningContext input){
        Objects.requireNonNull(input);
        List<Issue> issues=new ArrayList<>();
        if(input.userId()==null||input.userId()<1)block(issues,Code.USER_REFERENCE_REQUIRED);
        if(input.age()==null)block(issues,Code.AGE_REQUIRED);
        else if(input.age()<18)block(issues,Code.ADULT_SCOPE_REQUIRED);
        if(input.trainingProfileVersion()==null)block(issues,Code.PROFILE_VERSION_REQUIRED);
        if(input.experience()==null)block(issues,Code.EXPERIENCE_REQUIRED);
        if(input.guidance()==null)review(issues,Code.GUIDANCE_NOT_SPECIFIED);
        if(input.scope()==null||input.scope()==PersonalPlanningContext.ScopeDeclaration.NOT_ANSWERED)
            block(issues,Code.SCOPE_DECLARATION_REQUIRED);
        else if(input.scope()==PersonalPlanningContext.ScopeDeclaration.PROFESSIONAL_REVIEW_NEEDED)
            block(issues,Code.PROFESSIONAL_REVIEW_REQUIRED);
        var goal=input.goal();
        if(goal==null||goal.id()==null||goal.id()<1||goal.version()==null||goal.version()<1)
            block(issues,Code.GOAL_REFERENCE_REQUIRED);
        if(goal!=null){
            if(goal.goalType()==null)block(issues,Code.GOAL_TYPE_REQUIRED);
            if(goal.trainingFocus()==null)block(issues,Code.TRAINING_FOCUS_REQUIRED);
            if(goal.requestedSessions()==null)block(issues,Code.SESSION_TARGET_REQUIRED);
            if(goal.priorities()==null)block(issues,Code.PRIORITIES_REQUIRED);
            else if(goal.priorities().contains(MuscleGroup.FULL_BODY))
                review(issues,Code.GENERAL_REGION_PRIORITY_REVIEW);
            if(goal.targetDate()!=null&&goal.targetDate().isBefore(input.evaluatedOn()))
                review(issues,Code.TARGET_DATE_EXPIRED);
        }
        var a=input.availability();
        if(a==null||a.positions()==null)block(issues,Code.AVAILABILITY_REQUIRED);
        else{
            if(a.positions().isEmpty())block(issues,Code.NO_AVAILABLE_POSITIONS);
            if(goal!=null&&goal.requestedSessions()!=null&&goal.requestedSessions()>a.positions().size())
                block(issues,Code.SESSION_TARGET_EXCEEDS_AVAILABILITY);
            for(Integer day:new TreeSet<>(a.positions()))
                if(a.minutesByPosition()==null||!a.minutesByPosition().containsKey(day))
                    issues.add(new Issue(Severity.BLOCKER,Code.SESSION_BUDGET_REQUIRED,day));
        }
        if(input.inventory()==null)block(issues,Code.INVENTORY_REQUIRED);
        else if(input.inventory().isEmpty())review(issues,Code.EMPTY_INVENTORY_REVIEW);
        if(input.excludedVariantCodes()==null)block(issues,Code.EXCLUSIONS_REQUIRED);
        return new Report(PersonalPlanningContext.CONTRACT_VERSION,POLICY_VERSION,
                issues.stream().noneMatch(i->i.severity()==Severity.BLOCKER),issues);
    }
    private static void block(List<Issue> issues,Code code){issues.add(new Issue(Severity.BLOCKER,code,null));}
    private static void review(List<Issue> issues,Code code){issues.add(new Issue(Severity.REVIEW,code,null));}
}
