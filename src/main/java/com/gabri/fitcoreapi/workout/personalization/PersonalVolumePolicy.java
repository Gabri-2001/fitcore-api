package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.ExerciseCategory;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.muscle.domain.MuscleRole;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis;
import java.time.LocalDate;
import java.util.*;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.*;

/** Internal initial planning envelopes. Engineering defaults, not physiological dose thresholds. */
public final class PersonalVolumePolicy {
    private PersonalVolumePolicy(){}
    public static final String VERSION="personal-volume-v1";
    public static final int HISTORY_WEEKS=4;
    public enum HistoryStatus { UNKNOWN, SPARSE_RECORDS, FOUR_WEEKS_WITH_RECORDS }
    public enum Scope { MAIN_RESISTANCE, SUPPORT_RESISTANCE, NO_RESISTANCE_TARGET }
    public enum GroupKind { BASE_COVERAGE, OPTIONAL, REVIEW_ONLY }
    public enum Availability { RELIABLE_PRIMARY, RELIABLE_SECONDARY_ONLY, NO_RELIABLE_CANDIDATE }
    public enum IssueCode { HISTORY_UNKNOWN, HISTORY_SPARSE, OBSERVED_BUDGET_REDUCED,
        PRIMARY_COVERAGE_GAP, PRIORITY_WITHOUT_PRIMARY, PRIORITY_REVIEW_ONLY, PRIORITY_BONUS_LIMIT,
        SUPPORT_DOSE_NOT_DEFINED, TIME_FIT_NOT_EVALUATED, BUDGET_AND_TARGETS_REQUIRE_ALLOCATION }
    public record WeekObservation(LocalDate startDate,LocalDate endDate,long recordedConventionalSets){
        public WeekObservation{
            Objects.requireNonNull(startDate);Objects.requireNonNull(endDate);
            if(!endDate.equals(startDate.plusDays(6))||recordedConventionalSets<0)throw new IllegalArgumentException("Invalid observation week");
        }
    }
    /** Counts are recorded lower bounds, never evidence of complete activity or tolerance. */
    public record History(List<WeekObservation> weeks){
        public History{weeks=List.copyOf(weeks);if(weeks.size()!=HISTORY_WEEKS)throw new IllegalArgumentException("Four observations required");}
        public static History endingBefore(LocalDate date,Map<LocalDate,Long> byDate){
            var start=date.minusDays(7L*HISTORY_WEEKS);
            for(var e:byDate.entrySet())if(e.getKey().isBefore(start)||!e.getKey().isBefore(date)||e.getValue()<0)
                throw new IllegalArgumentException("Observation outside window");
            var out=new ArrayList<WeekObservation>();
            for(int i=0;i<HISTORY_WEEKS;i++){
                var from=start.plusWeeks(i);long count=0;
                for(int d=0;d<7;d++)count=Math.addExact(count,byDate.getOrDefault(from.plusDays(d),0L));
                out.add(new WeekObservation(from,from.plusDays(6),count));
            }
            return new History(out);
        }
    }
    public record HistorySummary(HistoryStatus status,List<WeekObservation> weeks,Long meanRecordedSetsFloor,
                                 boolean completenessEstablished,boolean toleranceEstablished){
        public HistorySummary{weeks=List.copyOf(weeks);}
    }
    /** Half-unit integers: 2 means one primary-set equivalent, 1 means one secondary-set equivalent. */
    public record ExposureBand(int minHalfUnits,int maxHalfUnits){
        public ExposureBand{if(minHalfUnits<0||maxHalfUnits<minHalfUnits)throw new IllegalArgumentException("Invalid exposure band");}
        public double minEstimatedSets(){return minHalfUnits/2.0;}
        public double maxEstimatedSets(){return maxHalfUnits/2.0;}
    }
    public record GroupTarget(MuscleGroup group,GroupKind kind,Integer priorityRank,Availability availability,
            ExposureBand preferredExposure,Integer preferredPrimarySets,boolean priorityBonusApplied,
            List<String> reliablePrimaryCandidates,List<String> reliableSecondaryCandidates){
        public GroupTarget{reliablePrimaryCandidates=List.copyOf(reliablePrimaryCandidates);reliableSecondaryCandidates=List.copyOf(reliableSecondaryCandidates);}
    }
    public record Issue(IssueCode code,MuscleGroup group){}
    public record Budget(int requestedSessions,int maximumSetsPerResistanceSession,int initialWeeklyCeiling,
                         int weeklyCeiling,Integer availableTimeUpperBoundMinutes,boolean exactTimeFitEstablished){}
    public record Report(String policyVersion,String evidencePolicyVersion,String accountingPolicyVersion,
            PersonalTrainingPolicy.ReviewStatus reviewStatus,ProgramGoal focus,Scope scope,HistorySummary history,
            Budget budget,List<GroupTarget> groups,List<Issue> issues,boolean allocationEstablished,
            boolean physiologicalDoseEstablished,boolean canGenerate,boolean canSave){
        public Report{groups=List.copyOf(groups);issues=List.copyOf(issues);}
    }
    private static final List<MuscleGroup> BASE=List.of(CHEST,BACK,SHOULDERS,QUADRICEPS,HAMSTRINGS,GLUTES,CALVES,CORE);
    private static final List<MuscleGroup> OPTIONAL=List.of(BICEPS,TRICEPS,FOREARMS,ADDUCTORS);
    private record Limits(int perSession,int weekly,int low,int high){}
    // Deliberately conservative proposal ranges on conventional resistance exposure, not a medical or empirical optimum.
    private static Limits limits(ProgramGoal f){
        return switch(f){
            case HYPERTROPHY->new Limits(6,24,4,8);
            case GENERAL_STRENGTH->new Limits(6,24,4,8);
            case GENERAL_FITNESS->new Limits(5,20,2,6);
            case CONDITIONING->new Limits(4,16,2,6);
            default->null;
        };
    }
    public static Report inspect(PersonalPlanningContext context,PersonalExerciseSelection.Report pool,History history){
        if(!PersonalPlanningReadiness.inspect(context).inputReady())throw new IllegalArgumentException("Complete planning context required");
        Objects.requireNonNull(pool);
        if(!PersonalExerciseSelection.POLICY_VERSION.equals(pool.policyVersion())||
                !PersonalExerciseSelection.REQUIREMENTS_VERSION.equals(pool.requirementsVersion()))
            throw new IllegalArgumentException("Current candidate policy required");
        var focus=context.goal().trainingFocus();var limits=limits(focus);
        var hs=summarizeHistory(context.evaluatedOn(),history);
        var issues=new ArrayList<Issue>();var targets=new ArrayList<GroupTarget>();
        var scope=limits!=null?Scope.MAIN_RESISTANCE:focus==ProgramGoal.AEROBIC_ENDURANCE?Scope.SUPPORT_RESISTANCE:Scope.NO_RESISTANCE_TARGET;
        if(limits==null){
            if(scope==Scope.SUPPORT_RESISTANCE)issues.add(new Issue(IssueCode.SUPPORT_DOSE_NOT_DEFINED,null));
            return report(focus,scope,hs,null,targets,issues);
        }
        int sessions=context.goal().requestedSessions();
        int initial=Math.min(limits.weekly(),sessions*limits.perSession());
        int ceiling=initial;
        switch(hs.status()){
            case UNKNOWN->issues.add(new Issue(IssueCode.HISTORY_UNKNOWN,null));
            case SPARSE_RECORDS->issues.add(new Issue(IssueCode.HISTORY_SPARSE,null));
            case FOUR_WEEKS_WITH_RECORDS->{
                ceiling=(int)Math.min(initial,hs.meanRecordedSetsFloor());
                if(ceiling<initial)issues.add(new Issue(IssueCode.OBSERVED_BUDGET_REDUCED,null));
            }
        }
        int capacity=context.availability().positions().stream().map(context.availability().minutesByPosition()::get)
                .sorted(Comparator.reverseOrder()).limit(sessions).mapToInt(Integer::intValue).sum();
        if(context.availability().weeklyMinutes()!=null)capacity=Math.min(capacity,context.availability().weeklyMinutes());
        var budget=new Budget(sessions,limits.perSession(),initial,ceiling,capacity,false);
        issues.add(new Issue(IssueCode.TIME_FIT_NOT_EVALUATED,null));
        issues.add(new Issue(IssueCode.BUDGET_AND_TARGETS_REQUIRE_ALLOCATION,null));
        var priorities=context.goal().priorities();
        var ordered=new ArrayList<MuscleGroup>(BASE);ordered.addAll(OPTIONAL);
        for(var g:priorities)if(!ordered.contains(g))ordered.add(g);
        var primary=new EnumMap<MuscleGroup,List<String>>(MuscleGroup.class);
        var secondary=new EnumMap<MuscleGroup,List<String>>(MuscleGroup.class);
        for(var c:pool.rankedCandidates()){
            if(c.status()!=PersonalExerciseSelection.Status.ELIGIBLE||c.focusFit()!=PersonalExerciseSelection.Fit.MAIN
                    ||(c.category()!=ExerciseCategory.STRENGTH&&c.category()!=ExerciseCategory.CORE)
                    ||c.requirements()==null||!context.inventory().containsAll(c.requirements())
                    ||context.excludedVariantCodes().contains(c.code()))continue;
            for(var g:c.groups())if(g.reliable()){
                if(g.role()==MuscleRole.PRIMARY)primary.computeIfAbsent(g.group(),k->new ArrayList<>()).add(c.code());
                if(g.role()==MuscleRole.SECONDARY)secondary.computeIfAbsent(g.group(),k->new ArrayList<>()).add(c.code());
            }
        }
        // At most the first two eligible explicit priorities receive a preference bonus; no extra total sets.
        var bonuses=new LinkedHashSet<MuscleGroup>();
        for(var g:priorities)if((BASE.contains(g)||OPTIONAL.contains(g))&&!primary.getOrDefault(g,List.of()).isEmpty()&&bonuses.size()<2)bonuses.add(g);
        for(var g:ordered){
            var prim=primary.getOrDefault(g,List.of()).stream().distinct().sorted().toList();
            var sec=secondary.getOrDefault(g,List.of()).stream().distinct().sorted().toList();
            var avail=!prim.isEmpty()?Availability.RELIABLE_PRIMARY:!sec.isEmpty()?Availability.RELIABLE_SECONDARY_ONLY:Availability.NO_RELIABLE_CANDIDATE;
            int rank=priorities.indexOf(g)+1;
            var kind=BASE.contains(g)?GroupKind.BASE_COVERAGE:OPTIONAL.contains(g)?GroupKind.OPTIONAL:GroupKind.REVIEW_ONLY;
            boolean bonus=bonuses.contains(g);
            if(kind==GroupKind.REVIEW_ONLY)issues.add(new Issue(IssueCode.PRIORITY_REVIEW_ONLY,g));
            if(kind==GroupKind.BASE_COVERAGE&&prim.isEmpty())issues.add(new Issue(IssueCode.PRIMARY_COVERAGE_GAP,g));
            if(rank>0&&kind!=GroupKind.REVIEW_ONLY&&prim.isEmpty())issues.add(new Issue(IssueCode.PRIORITY_WITHOUT_PRIMARY,g));
            if(rank>0&&kind!=GroupKind.REVIEW_ONLY&&!prim.isEmpty()&&!bonus)issues.add(new Issue(IssueCode.PRIORITY_BONUS_LIMIT,g));
            ExposureBand band=null;Integer preferredPrimary=null;
            if(kind!=GroupKind.REVIEW_ONLY){
                int low=kind==GroupKind.BASE_COVERAGE?limits.low():0;
                int high=kind==GroupKind.BASE_COVERAGE?limits.high():4;
                if(bonus){low+=2;high+=2;}
                // Individual band cannot exceed all available conventional sets; collective fit is not established.
                int bound=ceiling*2;
                band=new ExposureBand(Math.min(low,bound),Math.min(high,bound));
                preferredPrimary=kind==GroupKind.BASE_COVERAGE||bonus?1:0;
            }
            targets.add(new GroupTarget(g,kind,rank==0?null:rank,avail,band,preferredPrimary,bonus,prim,sec));
        }
        return report(focus,scope,hs,budget,targets,issues);
    }
    private static HistorySummary summarizeHistory(LocalDate date,History history){
        if(history==null)return new HistorySummary(HistoryStatus.UNKNOWN,List.of(),null,false,false);
        long total=0;boolean all=true;var start=date.minusWeeks(HISTORY_WEEKS);
        for(int i=0;i<HISTORY_WEEKS;i++){
            var w=history.weeks().get(i);
            if(!w.startDate().equals(start.plusWeeks(i)))throw new IllegalArgumentException("History must be contiguous and end before evaluation date");
            total=Math.addExact(total,w.recordedConventionalSets());all&=w.recordedConventionalSets()>0;
        }
        return new HistorySummary(total==0?HistoryStatus.UNKNOWN:all?HistoryStatus.FOUR_WEEKS_WITH_RECORDS:HistoryStatus.SPARSE_RECORDS,
                history.weeks(),all?total/HISTORY_WEEKS:null,false,false);
    }
    private static Report report(ProgramGoal f,Scope scope,HistorySummary h,Budget b,List<GroupTarget> groups,List<Issue> issues){
        return new Report(VERSION,PersonalTrainingPolicy.VERSION,WeeklyTrainingAnalysis.POLICY_VERSION,
                PersonalTrainingPolicy.ReviewStatus.INTERNAL_REVIEW_REQUIRED,f,scope,h,b,groups,issues,false,false,false,false);
    }
}
