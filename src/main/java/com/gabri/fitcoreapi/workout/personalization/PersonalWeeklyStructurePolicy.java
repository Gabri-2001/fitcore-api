package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.muscle.domain.MuscleRole;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyRecoveryAnalysis;
import java.util.*;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.CHEST;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.BACK;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.SHOULDERS;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.BICEPS;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.TRICEPS;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.FOREARMS;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.QUADRICEPS;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.HAMSTRINGS;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.GLUTES;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.CALVES;
import static com.gabri.fitcoreapi.muscle.domain.MuscleGroup.ADDUCTORS;
import static com.gabri.fitcoreapi.workout.domain.WorkoutDayType.*;

/** Compares skeletons, not sessions. No exercises, sets or recovery times are allocated. */
public final class PersonalWeeklyStructurePolicy {
    private PersonalWeeklyStructurePolicy(){}
    public static final String VERSION="personal-weekly-structure-v1";
    public enum Family { FULL_BODY, UPPER_LOWER, PUSH_PULL_LEGS, HYBRID }
    public enum Issue { NON_RESISTANCE_STRUCTURE_DEFERRED, MIXED_MODALITIES_DEFERRED,
        INSUFFICIENT_WEEKLY_SETS_FOR_REQUESTED_RESISTANCE_DAYS, SLOT_WITHOUT_OPTIONS,
        BASE_PRIMARY_OPPORTUNITY_MISSING, PRIORITY_OPPORTUNITY_MISSING, ALLOCATION_AND_TIME_FIT_PENDING }
    public record Slot(int position,WorkoutDayType dayType,boolean available,Integer timeLimitMinutes,
                       List<MuscleGroup> intendedPrimaryGroups,List<String> allowedVariantCodes,
                       List<MuscleGroup> possiblePrimaryGroups,List<MuscleGroup> possibleSecondaryGroups){
        public Slot{intendedPrimaryGroups=List.copyOf(intendedPrimaryGroups);allowedVariantCodes=List.copyOf(allowedVariantCodes);
            possiblePrimaryGroups=List.copyOf(possiblePrimaryGroups);possibleSecondaryGroups=List.copyOf(possibleSecondaryGroups);}
    }
    public record Gap(int fromPosition,int toPosition,int calendarDayGap,boolean crossesCycleBoundary){}
    public record Opportunity(MuscleGroup group,List<Integer> primaryPositions,List<Integer> secondaryPositions,
                              List<Gap> possiblePrimaryGaps){
        public Opportunity{primaryPositions=List.copyOf(primaryPositions);secondaryPositions=List.copyOf(secondaryPositions);
            possiblePrimaryGaps=List.copyOf(possiblePrimaryGaps);}
    }
    public record PotentialOverlap(MuscleGroup group,int firstPosition,int nextPosition,boolean crossesCycleBoundary,
                                   boolean primaryPossible){}
    public record Comparison(Family family,List<Slot> slots,List<Opportunity> opportunities,List<PotentialOverlap> potentialOverlaps,
            List<MuscleGroup> baseWithoutPrimaryOpportunity,List<MuscleGroup> prioritiesWithoutPrimaryOpportunity,
            List<Integer> positionsWithoutOptions,int priorityOpportunityDeficit,int adjacentPrimaryPotentialPairs,
            int adjacentActivePairs,int maximumResistanceSetsForStructure,int availableTimeUpperBoundMinutes,
            boolean necessaryConditionsMet,List<Issue> issues){
        public Comparison{slots=List.copyOf(slots);opportunities=List.copyOf(opportunities);potentialOverlaps=List.copyOf(potentialOverlaps);
            baseWithoutPrimaryOpportunity=List.copyOf(baseWithoutPrimaryOpportunity);
            prioritiesWithoutPrimaryOpportunity=List.copyOf(prioritiesWithoutPrimaryOpportunity);
            positionsWithoutOptions=List.copyOf(positionsWithoutOptions);issues=List.copyOf(issues);}
    }
    public record Report(String policyVersion,String volumePolicyVersion,String prescriptionPolicyVersion,String downstreamRecoveryPolicyVersion,
            PersonalTrainingPolicy.ReviewStatus reviewStatus,int evaluatedStructures,List<Comparison> comparisons,
            Family preferredFamily,List<Issue> issues,boolean allocationEstablished,boolean timeFitEstablished,
            boolean recoveryEstablished,boolean canGenerate,boolean canSave){
        public Report{comparisons=List.copyOf(comparisons);issues=List.copyOf(issues);}
    }
    private static final Set<MuscleGroup> UPPER_GROUPS=Set.of(CHEST,BACK,SHOULDERS,BICEPS,TRICEPS,FOREARMS);
    private static final Set<MuscleGroup> LOWER_GROUPS=Set.of(QUADRICEPS,HAMSTRINGS,GLUTES,CALVES,ADDUCTORS,MuscleGroup.CORE);
    private static final Set<MuscleGroup> PUSH_GROUPS=Set.of(CHEST,SHOULDERS,TRICEPS);
    private static final Set<MuscleGroup> PULL_GROUPS=Set.of(BACK,BICEPS,FOREARMS);
    private static final Set<MuscleGroup> TRACKED;
    static {var g=EnumSet.copyOf(UPPER_GROUPS);g.addAll(LOWER_GROUPS);TRACKED=Collections.unmodifiableSet(g);}
    private static Set<MuscleGroup> intended(WorkoutDayType t){
        return switch(t){case FULL_BODY->TRACKED;case UPPER->UPPER_GROUPS;case LOWER,LEGS->LOWER_GROUPS;
            case PUSH->PUSH_GROUPS;case PULL->PULL_GROUPS;default->Set.of();};
    }
    private record Template(Family family,List<WorkoutDayType> sequence){}
    private static List<WorkoutDayType> repeat(int n,WorkoutDayType... sequence){
        var l=new ArrayList<WorkoutDayType>();for(int i=0;i<n;i++)l.add(sequence[i%sequence.length]);return l;
    }
    private static List<Template> templates(int n){
        var result=new ArrayList<Template>();result.add(new Template(Family.FULL_BODY,repeat(n,FULL_BODY)));
        if(n>=2)result.add(new Template(Family.UPPER_LOWER,repeat(n,UPPER,LOWER)));
        if(n>=3){
            result.add(new Template(Family.PUSH_PULL_LEGS,repeat(n,PUSH,PULL,LEGS)));
            var hybrid=new ArrayList<>(repeat(n-1,UPPER,LOWER));hybrid.add(FULL_BODY);
            result.add(new Template(Family.HYBRID,hybrid));
        }
        if(n>=5){var hybrid=new ArrayList<>(List.of(PUSH,PULL,LEGS));hybrid.addAll(repeat(n-3,UPPER,LOWER));
            result.add(new Template(Family.HYBRID,hybrid));}
        return result;
    }
    public static Report inspect(PersonalPlanningContext ctx,PersonalExerciseSelection.Report pool,PersonalVolumePolicy.Report volume,
                                 PersonalPrescriptionPolicy.Report prescriptions){
        if(!PersonalPlanningReadiness.inspect(ctx).inputReady())throw new IllegalArgumentException("Complete planning context required");
        Objects.requireNonNull(pool);Objects.requireNonNull(volume);Objects.requireNonNull(prescriptions);
        if(!PersonalExerciseSelection.POLICY_VERSION.equals(pool.policyVersion())||
                !PersonalExerciseSelection.REQUIREMENTS_VERSION.equals(pool.requirementsVersion())||
                !PersonalVolumePolicy.VERSION.equals(volume.policyVersion())||
                !PersonalPrescriptionPolicy.VERSION.equals(prescriptions.policyVersion())||volume.focus()!=ctx.goal().trainingFocus())
            throw new IllegalArgumentException("Current compatible policies required");
        var issues=new ArrayList<Issue>();
        if(volume.scope()!=PersonalVolumePolicy.Scope.MAIN_RESISTANCE||volume.budget()==null){
            issues.add(Issue.NON_RESISTANCE_STRUCTURE_DEFERRED);return report(0,List.of(),null,issues);
        }
        int n=ctx.goal().requestedSessions();
        if(volume.budget().requestedSessions()!=n)throw new IllegalArgumentException("Volume frequency mismatch");
        if(volume.budget().weeklyCeiling()<n)issues.add(Issue.INSUFFICIENT_WEEKLY_SETS_FOR_REQUESTED_RESISTANCE_DAYS);
        if(volume.focus()==ProgramGoal.GENERAL_FITNESS||volume.focus()==ProgramGoal.CONDITIONING)
            issues.add(Issue.MIXED_MODALITIES_DEFERRED);
        issues.add(Issue.ALLOCATION_AND_TIME_FIT_PENDING);
        var options=new HashSet<String>();
        for(var o:prescriptions.options())if(o.status()==PersonalPrescriptionPolicy.Status.OPTION_AVAILABLE)options.add(o.variantCode());
        var candidates=pool.rankedCandidates().stream().filter(c->options.contains(c.code())&&c.status()==PersonalExerciseSelection.Status.ELIGIBLE
                &&c.focusFit()==PersonalExerciseSelection.Fit.MAIN&&c.requirements()!=null&&ctx.inventory().containsAll(c.requirements())
                &&!ctx.excludedVariantCodes().contains(c.code())).toList();
        var byType=new EnumMap<WorkoutDayType,List<PersonalExerciseSelection.Candidate>>(WorkoutDayType.class);
        for(var t:List.of(FULL_BODY,UPPER,LOWER,PUSH,PULL,LEGS)){
            var scope=intended(t);
            byType.put(t,candidates.stream().filter(c->{
                var primary=c.groups().stream().filter(g->g.reliable()&&g.role()==MuscleRole.PRIMARY&&TRACKED.contains(g.group()))
                        .map(PersonalExerciseSelection.GroupEvidence::group).toList();
                return !primary.isEmpty()&&scope.containsAll(primary);
            }).toList());
        }
        var best=new EnumMap<Family,Comparison>(Family.class);int evaluated=0;
        var available=ctx.availability().positions();
        // Exhaustive bounded search over subsets (at most 35) and rotations of a small fixed library.
        for(int mask=1;mask<128;mask++){
            if(Integer.bitCount(mask)!=n)continue;
            var positions=new ArrayList<Integer>();for(int d=1;d<=7;d++)if((mask&(1<<(d-1)))!=0)positions.add(d);
            if(!available.containsAll(positions))continue;
            var seen=new HashSet<List<WorkoutDayType>>();
            for(var template:templates(n))for(int rotation=0;rotation<n;rotation++){
                var seq=new ArrayList<>(template.sequence());Collections.rotate(seq,rotation);
                if(!seen.add(List.copyOf(seq)))continue;
                var c=compare(ctx,volume,template.family(),positions,seq,byType);
                evaluated++;var old=best.get(c.family());if(old==null||ORDER.compare(c,old)<0)best.put(c.family(),c);
            }
        }
        var ranked=best.values().stream().sorted(ORDER).toList();
        var preferred=ranked.stream().filter(Comparison::necessaryConditionsMet).findFirst().map(Comparison::family).orElse(null);
        return report(evaluated,ranked,preferred,issues);
    }
    private static Comparison compare(PersonalPlanningContext ctx,PersonalVolumePolicy.Report volume,Family family,List<Integer> positions,
                                      List<WorkoutDayType> sequence,Map<WorkoutDayType,List<PersonalExerciseSelection.Candidate>> byType){
        var slots=new ArrayList<Slot>();var empty=new ArrayList<Integer>();int minutes=0;
        for(int d=1;d<=7;d++){
            int i=positions.indexOf(d);var t=i<0?REST:sequence.get(i);
            boolean available=ctx.availability().positions().contains(d);
            Integer time=available?ctx.availability().minutesByPosition().get(d):null;
            var rows=byType.getOrDefault(t,List.of());
            if(i>=0){minutes+=time;if(rows.isEmpty())empty.add(d);}
            slots.add(new Slot(d,t,available,time,intended(t).stream().sorted().toList(),
                    rows.stream().map(PersonalExerciseSelection.Candidate::code).toList(),
                    groups(rows,MuscleRole.PRIMARY),groups(rows,MuscleRole.SECONDARY)));
        }
        if(ctx.availability().weeklyMinutes()!=null)minutes=Math.min(minutes,ctx.availability().weeklyMinutes());
        var opportunities=new ArrayList<Opportunity>();var overlaps=new ArrayList<PotentialOverlap>();
        for(var g:TRACKED.stream().sorted().toList()){
            var primary=slots.stream().filter(s->s.possiblePrimaryGroups().contains(g)).map(Slot::position).toList();
            var secondary=slots.stream().filter(s->s.possibleSecondaryGroups().contains(g)).map(Slot::position).toList();
            opportunities.add(new Opportunity(g,primary,secondary,gaps(primary)));
            for(int d=1;d<=7;d++){
                int next=d%7+1;boolean p1=primary.contains(d),p2=primary.contains(next);
                if((p1||secondary.contains(d))&&(p2||secondary.contains(next)))
                    overlaps.add(new PotentialOverlap(g,d,next,d==7,p1||p2));
            }
        }
        var missingBase=volume.groups().stream().filter(g->g.kind()==PersonalVolumePolicy.GroupKind.BASE_COVERAGE)
                .map(PersonalVolumePolicy.GroupTarget::group).filter(g->count(opportunities,g)==0).toList();
        var priorities=ctx.goal().priorities().stream().filter(TRACKED::contains).toList();
        var missingPriorities=priorities.stream().filter(g->count(opportunities,g)==0).toList();
        // Prefer up to two opportunities for priorities, not unlimited frequency.
        int deficit=priorities.stream().mapToInt(g->Math.max(0,Math.min(2,positions.size())-count(opportunities,g))).sum();
        int adjacent=0;for(int d:positions)if(positions.contains(d%7+1))adjacent++;
        int primaryPairs=(int)overlaps.stream().filter(PotentialOverlap::primaryPossible).count();
        int max=Math.min(volume.budget().weeklyCeiling(),positions.size()*volume.budget().maximumSetsPerResistanceSession());
        var issues=new ArrayList<Issue>();
        if(max<positions.size())issues.add(Issue.INSUFFICIENT_WEEKLY_SETS_FOR_REQUESTED_RESISTANCE_DAYS);
        if(!empty.isEmpty())issues.add(Issue.SLOT_WITHOUT_OPTIONS);
        if(!missingBase.isEmpty())issues.add(Issue.BASE_PRIMARY_OPPORTUNITY_MISSING);
        if(!missingPriorities.isEmpty())issues.add(Issue.PRIORITY_OPPORTUNITY_MISSING);
        issues.add(Issue.ALLOCATION_AND_TIME_FIT_PENDING);
        return new Comparison(family,slots,opportunities,overlaps,missingBase,missingPriorities,empty,deficit,primaryPairs,adjacent,max,minutes,
                empty.isEmpty()&&max>=positions.size()&&missingBase.isEmpty()&&missingPriorities.isEmpty(),issues);
    }
    private static List<MuscleGroup> groups(List<PersonalExerciseSelection.Candidate> rows,MuscleRole role){
        return rows.stream().flatMap(c->c.groups().stream()).filter(g->g.reliable()&&g.role()==role&&TRACKED.contains(g.group()))
                .map(PersonalExerciseSelection.GroupEvidence::group).distinct().sorted().toList();
    }
    private static int count(List<Opportunity> rows,MuscleGroup g){return rows.stream().filter(o->o.group()==g)
            .mapToInt(o->o.primaryPositions().size()).findFirst().orElse(0);}
    private static List<Gap> gaps(List<Integer> days){
        var result=new ArrayList<Gap>();
        for(int i=0;i<days.size();i++){int from=days.get(i),to=days.get((i+1)%days.size());boolean wrap=i==days.size()-1;
            result.add(new Gap(from,to,wrap?7-from+to:to-from,wrap));}
        return result;
    }
    private static final Comparator<Comparison> ORDER=Comparator
            .comparing((Comparison c)->!c.necessaryConditionsMet())
            .thenComparingInt(c->c.positionsWithoutOptions().size())
            .thenComparingInt(c->c.baseWithoutPrimaryOpportunity().size())
            .thenComparingInt(c->c.prioritiesWithoutPrimaryOpportunity().size())
            .thenComparingInt(Comparison::priorityOpportunityDeficit)
            .thenComparingInt(Comparison::adjacentPrimaryPotentialPairs)
            .thenComparingInt(Comparison::adjacentActivePairs)
            .thenComparing(Comparator.comparingInt(Comparison::availableTimeUpperBoundMinutes).reversed())
            .thenComparing(Comparison::family)
            .thenComparing(c->c.slots().stream().map(s->s.dayType().name()).reduce("",(a,b)->a+"/"+b));
    private static Report report(int evaluated,List<Comparison> ranked,Family preferred,List<Issue> issues){
        return new Report(VERSION,PersonalVolumePolicy.VERSION,PersonalPrescriptionPolicy.VERSION,WeeklyRecoveryAnalysis.POLICY_VERSION,
                PersonalTrainingPolicy.ReviewStatus.INTERNAL_REVIEW_REQUIRED,evaluated,ranked,preferred,issues,false,false,false,false,false);
    }
}
