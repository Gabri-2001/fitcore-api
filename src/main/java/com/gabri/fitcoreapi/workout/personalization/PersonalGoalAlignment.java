package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.goal.domain.GoalType;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Arithmetic and structural coherence, not an outcome forecast or training prescription. */
public final class PersonalGoalAlignment {
    private PersonalGoalAlignment(){}
    public static final String POLICY_VERSION="personal-goal-alignment-v1";
    public enum Severity { BLOCKER, REVIEW }
    public enum Code { GOAL_NOT_YET_EFFECTIVE, LEGACY_GOAL_INPUT_INVALID, INVALID_BODY_TARGET,
        TARGET_MUSCLE_EXCEEDS_WEIGHT, TARGET_COMPONENTS_REQUIRE_REVIEW, FOCUS_ALIGNMENT_REVIEW,
        MUSCLE_PRIORITIES_WITH_NON_STRENGTH_FOCUS, BASELINE_REQUIRED, BASELINE_INVALID,
        TARGET_DIRECTION_REVIEW, TARGET_DATE_REACHED_WITH_GAP, TARGET_DATE_EXPIRED }
    public enum Metric { WEIGHT_KG, BODY_FAT_PERCENTAGE, MUSCLE_MASS_KG }
    public enum TimelineStatus { NOT_SPECIFIED, FUTURE, TODAY, EXPIRED }
    public record Issue(Severity severity,Code code,Metric metric){}
    public record Targets(BigDecimal weightKg,BigDecimal bodyFatPercentage,BigDecimal muscleMassKg,LocalDate startDate){}
    public record Measurement(Long recordId,LocalDate date,BigDecimal value){}
    public record MetricGap(Metric metric,BigDecimal target,Measurement baseline,BigDecimal difference,
                            BigDecimal requiredChangePerWeek){}
    public record Capacity(Integer availablePositions,Integer requestedSessions,Integer declaredWeeklyLimitMinutes,
                           Integer maximumBudgetForRequestedSessionsMinutes){}
    public record Report(String policyVersion,List<ProgramGoal> alignedFocusOptions,List<MuscleGroup> priorities,
                         TimelineStatus timelineStatus,Long daysUntilTarget,List<MetricGap> metrics,Capacity capacity,
                         boolean structuralChecksPassed,boolean outcomeFeasibilityEstablished,List<Issue> issues){
        public Report{alignedFocusOptions=List.copyOf(alignedFocusOptions);priorities=priorities==null?null:List.copyOf(priorities);
            metrics=List.copyOf(metrics);issues=List.copyOf(issues);}
    }

    /** Suggested focus categories are not medical or sports approval, and never auto-selected. */
    public static List<ProgramGoal> options(GoalType type){
        if(type==null)return List.of();
        return switch(type){
            case MUSCLE_GAIN -> List.of(ProgramGoal.HYPERTROPHY,ProgramGoal.GENERAL_STRENGTH);
            case FAT_LOSS, RECOMPOSITION -> List.of(ProgramGoal.HYPERTROPHY,ProgramGoal.GENERAL_STRENGTH,ProgramGoal.GENERAL_FITNESS);
            case MAINTENANCE -> List.of(ProgramGoal.GENERAL_FITNESS,ProgramGoal.GENERAL_STRENGTH,ProgramGoal.AEROBIC_ENDURANCE,
                    ProgramGoal.MOBILITY,ProgramGoal.CONDITIONING,ProgramGoal.HYPERTROPHY);
            case PERFORMANCE -> List.of(ProgramGoal.GENERAL_STRENGTH,ProgramGoal.AEROBIC_ENDURANCE,ProgramGoal.CONDITIONING,
                    ProgramGoal.MOBILITY,ProgramGoal.HYPERTROPHY,ProgramGoal.GENERAL_FITNESS);
        };
    }

    public static Report assess(PersonalPlanningContext context,Targets targets,Map<Metric,Measurement> baselines){
        Objects.requireNonNull(context);Objects.requireNonNull(baselines);
        var goal=context.goal();var issues=new ArrayList<Issue>();var metrics=new ArrayList<MetricGap>();
        var aligned=options(goal==null?null:goal.goalType());
        LocalDate targetDate=goal==null?null:goal.targetDate();
        Long days=targetDate==null?null:ChronoUnit.DAYS.between(context.evaluatedOn(),targetDate);
        var timeline=days==null?TimelineStatus.NOT_SPECIFIED:days>0?TimelineStatus.FUTURE:days==0?TimelineStatus.TODAY:TimelineStatus.EXPIRED;
        if(timeline==TimelineStatus.EXPIRED)review(issues,Code.TARGET_DATE_EXPIRED,null);
        if(goal!=null){
            if(goal.trainingFocus()!=null&&!aligned.contains(goal.trainingFocus()))
                review(issues,Code.FOCUS_ALIGNMENT_REVIEW,null);
            if(goal.priorities()!=null&&goal.priorities().stream().anyMatch(g->g!=MuscleGroup.FULL_BODY)
                    &&(goal.trainingFocus()==ProgramGoal.MOBILITY||goal.trainingFocus()==ProgramGoal.AEROBIC_ENDURANCE))
                review(issues,Code.MUSCLE_PRIORITIES_WITH_NON_STRENGTH_FOCUS,null);
        }
        if(targets!=null){
            if(targets.startDate()!=null&&targets.startDate().isAfter(context.evaluatedOn()))
                block(issues,Code.GOAL_NOT_YET_EFFECTIVE,null);
            var weight=targets.weightKg();var fat=targets.bodyFatPercentage();var muscle=targets.muscleMassKg();
            if(weight!=null&&muscle!=null&&valid(Metric.WEIGHT_KG,weight)&&valid(Metric.MUSCLE_MASS_KG,muscle)){
                if(muscle.compareTo(weight)>0)block(issues,Code.TARGET_MUSCLE_EXCEEDS_WEIGHT,Metric.MUSCLE_MASS_KG);
                else if(fat!=null&&valid(Metric.BODY_FAT_PERCENTAGE,fat)
                        &&muscle.compareTo(weight.multiply(BigDecimal.ONE.subtract(fat.movePointLeft(2))))>0)
                    review(issues,Code.TARGET_COMPONENTS_REQUIRE_REVIEW,Metric.MUSCLE_MASS_KG);
            }
            gap(metrics,issues,Metric.WEIGHT_KG,weight,baselines.get(Metric.WEIGHT_KG),context,days);
            gap(metrics,issues,Metric.BODY_FAT_PERCENTAGE,fat,baselines.get(Metric.BODY_FAT_PERCENTAGE),context,days);
            gap(metrics,issues,Metric.MUSCLE_MASS_KG,muscle,baselines.get(Metric.MUSCLE_MASS_KG),context,days);
        }
        return new Report(POLICY_VERSION,aligned,goal==null?null:goal.priorities(),timeline,days,metrics,capacity(context),
                issues.stream().noneMatch(i->i.severity()==Severity.BLOCKER),false,issues);
    }
    private static void gap(List<MetricGap> gaps,List<Issue> issues,Metric metric,BigDecimal target,Measurement baseline,
                            PersonalPlanningContext context,Long days){
        if(target==null)return;
        if(!valid(metric,target)){block(issues,Code.INVALID_BODY_TARGET,metric);gaps.add(new MetricGap(metric,target,null,null,null));return;}
        if(baseline==null){review(issues,Code.BASELINE_REQUIRED,metric);gaps.add(new MetricGap(metric,target,null,null,null));return;}
        if(baseline.recordId()==null||baseline.recordId()<1||baseline.date()==null||baseline.date().isAfter(context.evaluatedOn())
                ||baseline.value()==null||!valid(metric,baseline.value())){
            review(issues,Code.BASELINE_INVALID,metric);gaps.add(new MetricGap(metric,target,null,null,null));return;
        }
        BigDecimal difference=target.subtract(baseline.value());
        BigDecimal rate=days!=null&&days>0?difference.multiply(BigDecimal.valueOf(7)).divide(BigDecimal.valueOf(days),3,RoundingMode.HALF_UP):null;
        gaps.add(new MetricGap(metric,target,baseline,difference,rate));
        if(days!=null&&days==0&&difference.signum()!=0)review(issues,Code.TARGET_DATE_REACHED_WITH_GAP,metric);
        var type=context.goal()==null?null:context.goal().goalType();
        if((type==GoalType.MUSCLE_GAIN&&metric==Metric.MUSCLE_MASS_KG&&difference.signum()<0)
                ||((type==GoalType.FAT_LOSS||type==GoalType.RECOMPOSITION)&&metric==Metric.BODY_FAT_PERCENTAGE&&difference.signum()>0)
                ||(type==GoalType.RECOMPOSITION&&metric==Metric.MUSCLE_MASS_KG&&difference.signum()<0))
            review(issues,Code.TARGET_DIRECTION_REVIEW,metric);
    }
    private static boolean valid(Metric m,BigDecimal v){
        return switch(m){case WEIGHT_KG->v.signum()>0;case MUSCLE_MASS_KG->v.signum()>=0;
            case BODY_FAT_PERCENTAGE->v.signum()>=0&&v.compareTo(BigDecimal.valueOf(100))<=0;};
    }
    private static Capacity capacity(PersonalPlanningContext c){
        var a=c.availability();Integer requested=c.goal()==null?null:c.goal().requestedSessions();
        if(a==null)return new Capacity(null,requested,null,null);
        var positions=a.positions();var budgets=a.minutesByPosition();Integer maximum=null;
        if(positions!=null&&requested!=null&&requested<=positions.size()&&budgets!=null&&budgets.keySet().containsAll(positions)){
            int sum=positions.stream().map(budgets::get).sorted(Comparator.reverseOrder()).limit(requested).mapToInt(Integer::intValue).sum();
            maximum=a.weeklyMinutes()==null?sum:Math.min(sum,a.weeklyMinutes());
        }
        return new Capacity(positions==null?null:positions.size(),requested,a.weeklyMinutes(),maximum);
    }
    private static void review(List<Issue> l,Code c,Metric m){l.add(new Issue(Severity.REVIEW,c,m));}
    private static void block(List<Issue> l,Code c,Metric m){l.add(new Issue(Severity.BLOCKER,c,m));}
}
