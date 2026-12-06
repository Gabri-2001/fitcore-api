package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static com.gabri.fitcoreapi.workout.service.TemplateValidationService.Severity;
import static com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Range;

/** Internal technical compatibility gate; no publication, prescription or plan writes. */
@Service
@Transactional(readOnly=true)
public class WeeklyProgramValidationService {
    public static final String POLICY_VERSION="weekly-validation-v1";
    private final WeeklyTemplateAnalysisService analysis;
    public WeeklyProgramValidationService(WeeklyTemplateAnalysisService analysis) { this.analysis=analysis; }

    /** Explicit relative availability; absent budgets/experience mean not assessed, not inferred. */
    public record Constraints(Set<Integer> availableDays,Map<Integer,Integer> maxSessionMinutes,
                              Integer maxWeeklyMinutes,WorkoutDayTemplate.ExperienceLevel experienceLevel) {
        public Constraints {
            availableDays=Set.copyOf(Objects.requireNonNull(availableDays));
            maxSessionMinutes=Map.copyOf(Objects.requireNonNull(maxSessionMinutes));
            if(availableDays.stream().anyMatch(d->d<1||d>7)
                    ||maxSessionMinutes.entrySet().stream().anyMatch(e->e.getKey()<1||e.getKey()>7||e.getValue()<1||e.getValue()>1440)
                    ||maxWeeklyMinutes!=null&&(maxWeeklyMinutes<1||maxWeeklyMinutes>10080))
                throw new IllegalArgumentException("Invalid weekly availability or budget");
        }
        public static Constraints unrestricted() { return new Constraints(Set.of(1,2,3,4,5,6,7),Map.of(),null,null); }
    }
    public record Issue(Severity severity,String code,Integer dayIndex,Integer otherDayIndex,Integer step,Integer option,
                        String muscleGroup,boolean crossesCycleBoundary,String detail) {}
    public record Report(String policyVersion,Constraints constraints,WeeklyTemplateAnalysisService.Result result,List<Issue> issues) {
        public boolean definitionValid() { return issues.stream().noneMatch(i->i.severity()==Severity.ERROR); }
        public boolean readyForGeneration() {
            return definitionValid() && result.analysis().weekly().selectionComplete() && result.duration().complete()
                    && result.selections().stream().allMatch(s->s.report().readyForGeneration())
                    && issues.stream().noneMatch(i->i.severity()==Severity.BLOCKER);
        }
        /** State only, not a public exposure decision. */
        public boolean approvedForPublication() {
            return result.reviewStatus()==WorkoutWeekTemplate.ReviewStatus.APPROVED
                    && result.publicationStatus()==WorkoutWeekTemplate.PublicationStatus.PUBLISHED;
        }
    }

    public Report validate(String code,int version,Set<TemplateCapability> inventory,
                           Map<Integer,Map<Integer,Integer>> preferences,Constraints constraints) {
        Objects.requireNonNull(constraints);
        return evaluate(analysis.analyze(code,version,inventory,preferences),constraints);
    }

    static Report evaluate(WeeklyTemplateAnalysisService.Result result,Constraints constraints) {
        var issues=new ArrayList<Issue>();
        for(var selection:result.selections()) {
            int day=selection.dayIndex();
            var report=selection.report();
            for(var i:report.issues()) issues.add(new Issue(i.severity(),i.code(),day,null,i.step(),i.option(),null,false,i.detail()));
            if(!report.readyForGeneration()&&report.issues().stream().noneMatch(i->i.severity()!=Severity.WARNING))
                issues.add(issue(Severity.BLOCKER,"DAILY_SELECTION_INCOMPLETE",day,"Daily selection is not executable"));
            if(report.resolution()!=null && !WorkoutDayType.REST.name().equals(report.resolution().dayType())
                    && WorkoutDayTemplate.ExperienceLevel.valueOf(report.resolution().experienceLevel()).ordinal()>result.experienceLevel().ordinal())
                issues.add(issue(Severity.ERROR,"DAILY_EXPERIENCE_EXCEEDS_PROGRAM",day,"Daily experience exceeds declared program experience"));
        }
        if(result.analysis().scheduledActiveDays()==0||result.goals().isEmpty())
            issues.add(issue(Severity.ERROR,"INVALID_WEEK_DEFINITION",null,"Weekly program requires an active day and goal"));
        if(constraints.experienceLevel()!=null && result.experienceLevel().ordinal()>constraints.experienceLevel().ordinal())
            issues.add(issue(Severity.BLOCKER,"EXPERIENCE_LEVEL_MISMATCH",null,"Program level exceeds the declared experience"));
        for(var day:result.analysis().days()) {
            if(day.dayType()==WorkoutDayType.REST) continue;
            if(!constraints.availableDays().contains(day.dayIndex()))
                issues.add(issue(Severity.BLOCKER,"DAY_UNAVAILABLE",day.dayIndex(),"Active position is outside declared availability"));
            var estimate=result.duration().days().get(day.dayIndex()-1).estimate();
            Integer budget=constraints.maxSessionMinutes().get(day.dayIndex());
            if(estimate!=null&&budget!=null) checkBudget(issues,estimate.seconds(),budget,day.dayIndex(),true);
        }
        if(constraints.maxWeeklyMinutes()!=null)
            checkBudget(issues,result.duration().includedSeconds(),constraints.maxWeeklyMinutes(),null,result.duration().complete());
        for(var i:result.analysis().weekly().mappingIssues())
            issues.add(new Issue(Severity.WARNING,i.code().name(),i.dayIndex(),null,i.stepOrder(),null,null,false,
                    "Review catalogue mapping for "+i.variantCode()));
        for(var r:result.analysis().recovery().reviews())
            issues.add(new Issue(Severity.WARNING,r.code().name(),r.firstDay(),r.secondDay(),null,null,r.group(),
                    r.crossesCycleBoundary(),"Review distribution of planned exposures; not a recovery prediction"));

        // An observed absence of primary participation is a review signal only, not a minimum-dose rule.
        boolean strengthGoal=result.goals().contains(WorkoutWeekTemplate.ProgramGoal.GENERAL_STRENGTH)
                ||result.goals().contains(WorkoutWeekTemplate.ProgramGoal.HYPERTROPHY);
        var summary=result.analysis().weekly();
        if(strengthGoal&&summary.selectionComplete()&&summary.noDetectedMissingMuscleMappings()) {
            var primary=new HashSet<String>();
            summary.muscleGroups().stream().filter(e->e.primarySets()>0).map(WeeklyTrainingAnalysis.Exposure::code).forEach(primary::add);
            for(var group:List.of(MuscleGroup.CHEST,MuscleGroup.BACK,MuscleGroup.SHOULDERS,MuscleGroup.QUADRICEPS,
                    MuscleGroup.HAMSTRINGS,MuscleGroup.GLUTES,MuscleGroup.CALVES,MuscleGroup.CORE))
                if(!primary.contains(group.name())) issues.add(new Issue(Severity.WARNING,"NO_OBSERVED_PRIMARY_EXPOSURE",
                        null,null,null,null,group.name(),false,"No primary participation observed in selected catalogue mappings; review coverage"));
        }
        return new Report(POLICY_VERSION,constraints,result,List.copyOf(issues));
    }
    private static void checkBudget(List<Issue> issues,Range range,int minutes,Integer day,boolean complete) {
        long limit=60L*minutes;
        String scope=day==null?"WEEK":"SESSION";
        if(range.min()>limit) issues.add(issue(Severity.BLOCKER,scope+"_ESTIMATED_MIN_EXCEEDS_BUDGET",day,
                "Estimated lower bound of included work "+range.min()+" s exceeds declared budget "+limit+" s"));
        else if(complete&&range.max()>limit) issues.add(issue(Severity.WARNING,scope+"_ESTIMATED_MAX_EXCEEDS_BUDGET",day,
                "Estimated upper bound "+range.max()+" s exceeds declared budget "+limit+" s"));
        // A partial total below budget cannot establish compatibility. Daily blockers remain visible.
    }
    private static Issue issue(Severity severity,String code,Integer day,String detail) {
        return new Issue(severity,code,day,null,null,null,null,false,detail);
    }
}
