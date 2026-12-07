package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyRecoveryAnalysis;
import java.util.*;

/** Bounded mixed-mode skeletons. A choice of mode/day is not a selected activity or recovery estimate. */
public final class PersonalMixedStructurePolicy {
    private PersonalMixedStructurePolicy(){}
    public static final String VERSION="personal-mixed-structure-v1";
    public enum Family { AEROBIC_ONLY, MOBILITY_ONLY, SEPARATE_CARDIO, CONCURRENT_CARDIO }
    public enum Issue { NO_CARDIO_OPTION, NO_MOBILITY_OPTION, NO_RESISTANCE_OPTION,
        RESISTANCE_COVERAGE_GAP, RESISTANCE_BUDGET_TOO_LOW, ALLOCATION_AND_TIME_FIT_PENDING }
    public record Slot(int position,WorkoutDayType dayType,boolean available,Integer timeLimitMinutes,
            boolean resistance,boolean cardio,boolean mobilityRequired,List<String> resistanceVariantCodes,
            List<Modality> cardioModalities,List<String> mobilityVariantCodes){
        public Slot{resistanceVariantCodes=List.copyOf(resistanceVariantCodes);cardioModalities=List.copyOf(cardioModalities);mobilityVariantCodes=List.copyOf(mobilityVariantCodes);}
    }
    public record PotentialOverlap(int resistancePosition,int cardioPosition,boolean sameDay,boolean crossesCycleBoundary){}
    public record Comparison(Family family,List<Slot> slots,int resistanceDays,int cardioDays,int mobilityDays,
            int resistanceSetCeiling,int availableTimeUpperBoundMinutes,List<PotentialOverlap> potentialLowerBodyCardioOverlaps,
            boolean necessaryConditionsMet,List<Issue> issues){
        public Comparison{slots=List.copyOf(slots);potentialLowerBodyCardioOverlaps=List.copyOf(potentialLowerBodyCardioOverlaps);issues=List.copyOf(issues);}
    }
    public record Report(String policyVersion,String downstreamRecoveryPolicyVersion,int evaluatedStructures,List<Comparison> comparisons,
            boolean allocationEstablished,boolean timeFitEstablished,boolean recoveryEstablished,boolean canGenerate,boolean canSave){
        public Report{comparisons=List.copyOf(comparisons);}
    }
    private static final Set<MuscleGroup> LOWER=Set.of(MuscleGroup.QUADRICEPS,MuscleGroup.HAMSTRINGS,MuscleGroup.GLUTES,MuscleGroup.CALVES,MuscleGroup.ADDUCTORS);
    public static Report inspect(PersonalPlanningContext ctx,PersonalVolumePolicy.Report volume,
            PersonalWeeklyStructurePolicy.Report resistance,PersonalCardioMobilityPolicy.Report options){
        if(!PersonalPlanningReadiness.inspect(ctx).inputReady())throw new IllegalArgumentException("Complete planning context required");
        Objects.requireNonNull(volume);Objects.requireNonNull(resistance);Objects.requireNonNull(options);
        if(!PersonalVolumePolicy.VERSION.equals(volume.policyVersion())||volume.focus()!=ctx.goal().trainingFocus()||
                !PersonalWeeklyStructurePolicy.VERSION.equals(resistance.policyVersion())||
                !PersonalCardioMobilityPolicy.VERSION.equals(options.policyVersion()))throw new IllegalArgumentException("Current compatible policies required");
        int n=ctx.goal().requestedSessions();var focus=ctx.goal().trainingFocus();
        var full=resistance.comparisons().stream().filter(c->c.family()==PersonalWeeklyStructurePolicy.Family.FULL_BODY).findFirst().orElse(null);
        var source=full==null?null:full.slots().stream().filter(s->s.dayType()==WorkoutDayType.FULL_BODY).findFirst().orElse(null);
        var best=new EnumMap<Family,Comparison>(Family.class);int evaluated=0;
        for(int mask=1;mask<128;mask++){
            if(Integer.bitCount(mask)!=n)continue;
            var days=new ArrayList<Integer>();for(int d=1;d<=7;d++)if((mask&(1<<(d-1)))!=0)days.add(d);
            if(!ctx.availability().positions().containsAll(days))continue;
            if(focus==ProgramGoal.AEROBIC_ENDURANCE||focus==ProgramGoal.MOBILITY){
                var family=focus==ProgramGoal.MOBILITY?Family.MOBILITY_ONLY:Family.AEROBIC_ONLY;
                keep(best,build(ctx,volume,full,source,options,family,days,Set.of()));evaluated++;
            }else{
                // One cardio slot in initial mixed skeletons; strength-only alternatives remain in 9E.4.
                for(int d:days){
                    keep(best,build(ctx,volume,full,source,options,Family.CONCURRENT_CARDIO,days,Set.of(d)));evaluated++;
                    if(n>=2){keep(best,build(ctx,volume,full,source,options,Family.SEPARATE_CARDIO,days,Set.of(d)));evaluated++;}
                }
            }
        }
        return new Report(VERSION,WeeklyRecoveryAnalysis.POLICY_VERSION,evaluated,best.values().stream().sorted(ORDER).toList(),false,false,false,false,false);
    }
    private static void keep(Map<Family,Comparison> best,Comparison c){var old=best.get(c.family());if(old==null||ORDER.compare(c,old)<0)best.put(c.family(),c);}
    private static Comparison build(PersonalPlanningContext ctx,PersonalVolumePolicy.Report volume,
            PersonalWeeklyStructurePolicy.Comparison full,PersonalWeeklyStructurePolicy.Slot source,PersonalCardioMobilityPolicy.Report options,
            Family family,List<Integer> days,Set<Integer> cardioPositions){
        var slots=new ArrayList<Slot>();int minutes=0,rd=0,cd=0,md=0;
        var modalities=options.cardio().stream().map(PersonalCardioMobilityPolicy.CardioOption::modality).toList();
        var mobility=options.mobility().stream().map(PersonalCardioMobilityPolicy.MobilityOption::variantCode).toList();
        var resistance=source==null?List.<String>of():source.allowedVariantCodes();
        for(int d=1;d<=7;d++){
            boolean active=days.contains(d),available=ctx.availability().positions().contains(d);
            Integer time=available?ctx.availability().minutesByPosition().get(d):null;
            boolean c=active&&(family==Family.AEROBIC_ONLY||cardioPositions.contains(d));
            boolean m=active&&family==Family.MOBILITY_ONLY;
            boolean r=active&&(family==Family.CONCURRENT_CARDIO||family==Family.SEPARATE_CARDIO&&!c);
            if(active)minutes+=time;if(r)rd++;if(c)cd++;if(m)md++;
            var type=r&&c?WorkoutDayType.MIXED:r?WorkoutDayType.FULL_BODY:c?WorkoutDayType.CARDIO:m?WorkoutDayType.MOBILITY:WorkoutDayType.REST;
            slots.add(new Slot(d,type,available,time,r,c,m,r?resistance:List.of(),c?modalities:List.of(),active?mobility:List.of()));
        }
        if(ctx.availability().weeklyMinutes()!=null)minutes=Math.min(minutes,ctx.availability().weeklyMinutes());
        int max=rd==0||volume.budget()==null?0:Math.min(volume.budget().weeklyCeiling(),rd*volume.budget().maximumSetsPerResistanceSession());
        var issues=new ArrayList<Issue>();
        if(cd>0&&modalities.isEmpty())issues.add(Issue.NO_CARDIO_OPTION);
        if(md>0&&mobility.isEmpty())issues.add(Issue.NO_MOBILITY_OPTION);
        if(rd>0){
            if(resistance.isEmpty())issues.add(Issue.NO_RESISTANCE_OPTION);
            if(full==null||!full.baseWithoutPrimaryOpportunity().isEmpty()||!full.prioritiesWithoutPrimaryOpportunity().isEmpty())
                issues.add(Issue.RESISTANCE_COVERAGE_GAP);
            if(max<rd)issues.add(Issue.RESISTANCE_BUDGET_TOO_LOW);
        }
        boolean necessary=issues.isEmpty();issues.add(Issue.ALLOCATION_AND_TIME_FIT_PENDING);
        var overlaps=new ArrayList<PotentialOverlap>();
        boolean lower=source!=null&&(source.possiblePrimaryGroups().stream().anyMatch(LOWER::contains)||source.possibleSecondaryGroups().stream().anyMatch(LOWER::contains));
        if(lower)for(var r:slots)if(r.resistance())for(var c:slots)if(c.cardio()){
            int diff=Math.abs(r.position()-c.position());
            if(diff==0||diff==1||diff==6)overlaps.add(new PotentialOverlap(r.position(),c.position(),diff==0,diff==6));
        }
        return new Comparison(family,slots,rd,cd,md,max,minutes,overlaps,necessary,issues);
    }
    private static final Comparator<Comparison> ORDER=Comparator.comparing((Comparison c)->!c.necessaryConditionsMet())
            .thenComparingInt(c->c.issues().size()).thenComparingInt(c->c.potentialLowerBodyCardioOverlaps().size())
            .thenComparing(Comparator.comparingInt(Comparison::availableTimeUpperBoundMinutes).reversed())
            .thenComparing(Comparison::family).thenComparing(c->c.slots().stream().map(s->s.dayType().name()).reduce("",(a,b)->a+"/"+b));
}
