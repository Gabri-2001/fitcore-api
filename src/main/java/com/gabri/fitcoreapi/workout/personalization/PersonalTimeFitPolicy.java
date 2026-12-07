package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Range;
import java.util.*;

/** Checks explicit selections against canonical options. No automatic allocation or prescription edits. */
public final class PersonalTimeFitPolicy {
    private PersonalTimeFitPolicy(){}
    public static final String VERSION="personal-time-fit-v1";
    public enum Fit { WITHIN_ESTIMATE, UPPER_RANGE_EXCEEDS, MINIMUM_EXCEEDS, NO_LIMIT }
    public enum IssueCode { STRUCTURE_CONDITIONS_NOT_MET, DAILY_RESISTANCE_CEILING_EXCEEDED,
        WEEKLY_RESISTANCE_CEILING_EXCEEDED, MIXED_FOCUS_CARDIO_MISSING }
    public enum AdjustmentKind { REDUCE_ONE_RESISTANCE_SET, REMOVE_OPTIONAL_MOBILITY }
    public record ResistanceChoice(String variantCode,int sets){
        public ResistanceChoice{
            if(variantCode==null||variantCode.isBlank()||variantCode.length()>200||sets<1||sets>2)
                throw new IllegalArgumentException("Invalid resistance choice");
        }
    }
    public record DayChoice(int position,List<ResistanceChoice> resistance,List<String> mobility,Modality cardio){
        public DayChoice{
            if(position<1||position>7||resistance==null||mobility==null||resistance.size()>74||mobility.size()>4)
                throw new IllegalArgumentException("Invalid day choices");
            resistance=List.copyOf(resistance);mobility=List.copyOf(mobility);
            if(mobility.stream().anyMatch(c->c.isBlank()||c.length()>200))
                throw new IllegalArgumentException("Invalid mobility code");
        }
    }
    public record Issue(IssueCode code,Integer position){}
    public record Duration(Range exerciseAndCardioSeconds,Range resistancePreparationReserveSeconds,
                           Range cardioTransitionSeconds,Range totalSeconds){}
    public record DayReport(int position,WorkoutDayType dayType,int resistanceSets,int mobilitySets,
            Integer limitMinutes,Duration duration,Fit fit,Long minimumOverrunSeconds,Long maximumOverrunSeconds){}
    public record Adjustment(int position,AdjustmentKind kind,String variantCode,Integer proposedSets,
            long savedMinimumEstimateSeconds,long savedMaximumEstimateSeconds,Range revisedDayEstimate,
            boolean requiresRevalidation){}
    public record Report(String policyVersion,String estimatorVersion,String family,
            List<DayReport> days,Range weeklySeconds,Integer weeklyLimitMinutes,Fit weeklyFit,
            int resistanceSets,int resistanceSetCeiling,List<Issue> issues,List<Adjustment> adjustments,
            boolean withinEstimatedLimits,boolean basicAllocationChecksPassed,boolean fullPlanValidated,
            boolean canGenerate,boolean canSave){
        public Report{days=List.copyOf(days);issues=List.copyOf(issues);adjustments=List.copyOf(adjustments);}
    }
    private record Slot(int position,WorkoutDayType type,boolean resistance,boolean cardio,boolean mobilityRequired,
            List<String> resistanceCodes,List<String> mobilityCodes,List<Modality> cardioModes){}
    private record Skeleton(List<Slot> slots,int ceiling,boolean necessary){}
    private record Resolved(ResistanceChoice choice,PersonalPrescriptionPolicy.Option option){}
    private record Selected(Slot slot,List<Resolved> resistance,List<PersonalCardioMobilityPolicy.MobilityOption> mobility,
                            PersonalCardioMobilityPolicy.CardioOption cardio){}
    public static Fit classify(Range seconds,Integer limitMinutes){
        if(limitMinutes==null)return Fit.NO_LIMIT;
        if(limitMinutes<1)throw new IllegalArgumentException("Invalid time limit");
        long limit=60L*limitMinutes;
        if(seconds.min()>limit)return Fit.MINIMUM_EXCEEDS;
        return seconds.max()>limit?Fit.UPPER_RANGE_EXCEEDS:Fit.WITHIN_ESTIMATE;
    }
    /** Shared timing plus an explicit provisional preparation reserve and one transition into contiguous cardio. */
    public static Duration measure(List<SessionDurationEstimator.ExerciseTiming> resistance,
            List<SessionDurationEstimator.ExerciseTiming> mobility,PersonalCardioMobilityPolicy.CardioOption cardio){
        var exercises=new ArrayList<>(resistance);exercises.addAll(mobility);
        var estimate=SessionDurationEstimator.estimate(exercises,cardio==null?List.of():cardio.doses(exercises.size()+1),0).seconds();
        var preparation=resistance.isEmpty()?new Range(0,0):new Range(300,600);
        var transition=cardio!=null&&!exercises.isEmpty()?new Range(30,60):new Range(0,0);
        return new Duration(estimate,preparation,transition,new Range(
                estimate.min()+preparation.min()+transition.min(),estimate.max()+preparation.max()+transition.max()));
    }
    public static Report inspect(PersonalPlanningContext ctx,PersonalExerciseSelection.Report pool,
            PersonalVolumePolicy.Report volume,PersonalPrescriptionPolicy.Report prescriptions,
            PersonalWeeklyStructurePolicy.Report structures,PersonalCardioMobilityPolicy.Report options,
            PersonalMixedStructurePolicy.Report mixed,String family,List<DayChoice> choices){
        if(!PersonalPlanningReadiness.inspect(ctx).inputReady())throw new IllegalArgumentException("Complete context required");
        if(!PersonalExerciseSelection.POLICY_VERSION.equals(pool.policyVersion())||
                !PersonalExerciseSelection.REQUIREMENTS_VERSION.equals(pool.requirementsVersion())||
                !PersonalVolumePolicy.VERSION.equals(volume.policyVersion())||volume.focus()!=ctx.goal().trainingFocus()||
                !PersonalPrescriptionPolicy.VERSION.equals(prescriptions.policyVersion())||
                !PersonalWeeklyStructurePolicy.VERSION.equals(structures.policyVersion())||
                !PersonalCardioMobilityPolicy.VERSION.equals(options.policyVersion())||
                !PersonalMixedStructurePolicy.VERSION.equals(mixed.policyVersion()))
            throw new IllegalArgumentException("Current compatible policies required");
        if(family==null||choices==null||choices.size()!=ctx.goal().requestedSessions())throw new IllegalArgumentException("Explicit requested days required");
        var skeleton=resolveSkeleton(family,structures,mixed,options);
        var byPosition=new TreeMap<Integer,DayChoice>();
        for(var choice:choices)if(byPosition.putIfAbsent(choice.position(),choice)!=null)throw new IllegalArgumentException("Duplicate day");
        var expected=skeleton.slots().stream().filter(s->s.type()!=WorkoutDayType.REST).map(Slot::position).toList();
        if(!byPosition.keySet().equals(new TreeSet<>(expected)))throw new IllegalArgumentException("Days differ from current structure");
        var byCode=new HashMap<String,PersonalPrescriptionPolicy.Option>();
        for(var o:prescriptions.options())if(o.status()==PersonalPrescriptionPolicy.Status.OPTION_AVAILABLE)byCode.put(o.variantCode(),o);
        var candidates=new HashMap<String,PersonalExerciseSelection.Candidate>();
        for(var c:pool.rankedCandidates())candidates.put(c.code(),c);
        var mobility=new HashMap<String,PersonalCardioMobilityPolicy.MobilityOption>();
        for(var o:options.mobility())mobility.put(o.variantCode(),o);
        var cardio=new EnumMap<Modality,PersonalCardioMobilityPolicy.CardioOption>(Modality.class);
        for(var o:options.cardio())cardio.put(o.modality(),o);
        var issues=new ArrayList<Issue>();var days=new ArrayList<DayReport>();var selected=new ArrayList<Selected>();
        if(!skeleton.necessary())issues.add(new Issue(IssueCode.STRUCTURE_CONDITIONS_NOT_MET,null));
        int sets=0;long lo=0,hi=0;
        for(var slot:skeleton.slots()){
            if(slot.type()==WorkoutDayType.REST)continue;
            var day=byPosition.get(slot.position());
            if(!ctx.availability().positions().contains(slot.position())||slot.resistance()!=!day.resistance().isEmpty()
                    ||slot.cardio()!=(day.cardio()!=null)||slot.mobilityRequired()&&day.mobility().isEmpty())
                throw new IllegalArgumentException("Required activity or availability mismatch");
            var usedBases=new HashSet<String>();var r=new ArrayList<Resolved>();
            for(var c:day.resistance()){
                var candidate=candidates.get(c.variantCode());var o=byCode.get(c.variantCode());
                if(!slot.resistanceCodes().contains(c.variantCode())||candidate==null||o==null||
                        candidate.requirements()==null||!ctx.inventory().containsAll(candidate.requirements())||
                        ctx.excludedVariantCodes().contains(c.variantCode())||!usedBases.add(candidate.exerciseCode()))
                    throw new IllegalArgumentException("Unavailable or duplicate base resistance exercise");
                o.withAllocatedSets(c.sets());r.add(new Resolved(c,o));
            }
            var m=new ArrayList<PersonalCardioMobilityPolicy.MobilityOption>();
            for(var code:day.mobility()){
                var o=mobility.get(code);var candidate=candidates.get(code);
                if(o==null||candidate==null||!slot.mobilityCodes().contains(code)||candidate.requirements()==null||
                        !ctx.inventory().containsAll(candidate.requirements())||ctx.excludedVariantCodes().contains(code)||
                        !usedBases.add(o.exerciseCode()))throw new IllegalArgumentException("Unavailable or duplicate mobility exercise");
                m.add(o);
            }
            var c=day.cardio()==null?null:cardio.get(day.cardio());
            if(day.cardio()!=null&&(c==null||!slot.cardioModes().contains(day.cardio())))
                throw new IllegalArgumentException("Unavailable cardio modality");
            var actual=new Selected(slot,List.copyOf(r),List.copyOf(m),c);selected.add(actual);
            int dailySets=r.stream().mapToInt(x->x.choice().sets()).sum();sets+=dailySets;
            if(dailySets>0&&(volume.budget()==null||dailySets>volume.budget().maximumSetsPerResistanceSession()))
                issues.add(new Issue(IssueCode.DAILY_RESISTANCE_CEILING_EXCEEDED,slot.position()));
            var duration=duration(actual);lo+=duration.totalSeconds().min();hi+=duration.totalSeconds().max();
            Integer limit=ctx.availability().minutesByPosition().get(slot.position());
            days.add(new DayReport(slot.position(),slot.type(),dailySets,m.size(),limit,duration,classify(duration.totalSeconds(),limit),
                    overrun(duration.totalSeconds().min(),limit),overrun(duration.totalSeconds().max(),limit)));
        }
        if(sets>skeleton.ceiling())issues.add(new Issue(IssueCode.WEEKLY_RESISTANCE_CEILING_EXCEEDED,null));
        if((volume.focus()==ProgramGoal.GENERAL_FITNESS||volume.focus()==ProgramGoal.CONDITIONING)&&selected.stream().noneMatch(s->s.cardio()!=null))
            issues.add(new Issue(IssueCode.MIXED_FOCUS_CARDIO_MISSING,null));
        var weekly=new Range(lo,hi);Integer weeklyLimit=ctx.availability().weeklyMinutes();var weeklyFit=classify(weekly,weeklyLimit);
        boolean weeklyOver=over(weeklyFit);var adjustments=new ArrayList<Adjustment>();
        for(int i=0;i<selected.size();i++)if(weeklyOver||over(days.get(i).fit()))adjustments.addAll(adjustments(selected.get(i)));
        boolean fits=!weeklyOver&&days.stream().allMatch(d->d.fit()==Fit.WITHIN_ESTIMATE);
        return new Report(VERSION,SessionDurationEstimator.POLICY_VERSION,family,days,weekly,weeklyLimit,weeklyFit,
                sets,skeleton.ceiling(),issues,adjustments,fits,issues.isEmpty(),false,false,false);
    }
    private static boolean over(Fit f){return f==Fit.MINIMUM_EXCEEDS||f==Fit.UPPER_RANGE_EXCEEDS;}
    private static Long overrun(long seconds,Integer minutes){return minutes==null?null:Math.max(0,seconds-60L*minutes);}
    private static Skeleton resolveSkeleton(String family,PersonalWeeklyStructurePolicy.Report structures,
            PersonalMixedStructurePolicy.Report mixed,PersonalCardioMobilityPolicy.Report options){
        var m=options.mobility().stream().map(PersonalCardioMobilityPolicy.MobilityOption::variantCode).toList();
        for(var c:structures.comparisons())if(c.family().name().equals(family))
            return new Skeleton(c.slots().stream().map(s->new Slot(s.position(),s.dayType(),s.dayType()!=WorkoutDayType.REST,false,false,
                    s.allowedVariantCodes(),s.dayType()==WorkoutDayType.REST?List.of():m,List.of())).toList(),c.maximumResistanceSetsForStructure(),c.necessaryConditionsMet());
        for(var c:mixed.comparisons())if(c.family().name().equals(family))
            return new Skeleton(c.slots().stream().map(s->new Slot(s.position(),s.dayType(),s.resistance(),s.cardio(),s.mobilityRequired(),
                    s.resistanceVariantCodes(),s.mobilityVariantCodes(),s.cardioModalities())).toList(),c.resistanceSetCeiling(),c.necessaryConditionsMet());
        throw new IllegalArgumentException("Structure family unavailable");
    }
    private static Duration duration(Selected s){
        return measure(s.resistance().stream().map(r->r.option().timing(r.choice().sets())).toList(),
                s.mobility().stream().map(PersonalCardioMobilityPolicy.MobilityOption::timing).toList(),s.cardio());
    }
    /** Single independent what-if changes; never applied and never an assurance of muscle coverage. */
    private static List<Adjustment> adjustments(Selected s){
        var out=new ArrayList<Adjustment>();var before=duration(s).totalSeconds();
        for(int i=0;i<s.resistance().size();i++){
            var r=s.resistance().get(i);int next=r.choice().sets()-1;
            if(next<r.option().sets().min())continue;
            var rows=new ArrayList<>(s.resistance());rows.set(i,new Resolved(new ResistanceChoice(r.choice().variantCode(),next),r.option()));
            var after=duration(new Selected(s.slot(),rows,s.mobility(),s.cardio())).totalSeconds();
            out.add(new Adjustment(s.slot().position(),AdjustmentKind.REDUCE_ONE_RESISTANCE_SET,r.choice().variantCode(),next,
                    before.min()-after.min(),before.max()-after.max(),after,true));
        }
        if(!s.slot().mobilityRequired())for(int i=0;i<s.mobility().size();i++){
            var rows=new ArrayList<>(s.mobility());var m=rows.remove(i);
            var after=duration(new Selected(s.slot(),s.resistance(),rows,s.cardio())).totalSeconds();
            out.add(new Adjustment(s.slot().position(),AdjustmentKind.REMOVE_OPTIONAL_MOBILITY,m.variantCode(),null,
                    before.min()-after.min(),before.max()-after.max(),after,true));
        }
        return out;
    }
}
