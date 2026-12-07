package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.workout.domain.BeginnerTemplateRequirements;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription.*;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import java.math.BigDecimal;
import java.util.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalExerciseSelection.*;

/** Provisional, conventional resistance prescription options; not a selected or approved workout. */
public final class PersonalPrescriptionPolicy {
    private PersonalPrescriptionPolicy(){}
    public static final String VERSION="personal-prescription-v1";
    public enum Function { COMPOUND, ACCESSORY, CORE, ISOMETRIC }
    public enum Status { OPTION_AVAILABLE, REVIEW_REQUIRED, DEFERRED }
    public enum Reason { NON_RESISTANCE_DEFERRED, SUPPORT_DOSE_DEFERRED, NO_VOLUME_BUDGET,
        UNIT_OR_CONTRACTION_UNREVIEWED, COUNTING_MODE_UNREVIEWED, CAPACITY_CONFIRMATION_REQUIRED,
        LOAD_NOT_ESTABLISHED, EFFORT_ESTIMATE_UNCERTAIN, TECHNIQUE_AND_COMFORT_REQUIRED }
    public record Band(int min,int max){public Band{if(min<1||max<min)throw new IllegalArgumentException("Invalid range");}}
    public record Option(String variantCode,Status status,Function function,Unit unit,CountingMode countingMode,
            Band sets,Band target,Integer rirMin,Integer rirMax,Integer restSeconds,BigDecimal targetLoadKg,
            List<Reason> reasons){
        public Option{reasons=List.copyOf(reasons);}
        /** One occurrence only. Caller must independently check cumulative weekly and daily allocation. */
        public TrainingPrescription withAllocatedSets(int allocated){
            if(status!=Status.OPTION_AVAILABLE||allocated<sets.min()||allocated>sets.max())
                throw new IllegalArgumentException("Occurrence outside reviewed option");
            return new TrainingPrescription(allocated,unit,target.min(),target.max(),countingMode,rirMin,rirMax,restSeconds);
        }
        public SessionDurationEstimator.ExerciseTiming timing(int allocated){
            var d=withAllocatedSets(allocated);
            var category=function==Function.COMPOUND?SessionDurationEstimator.RestCategory.COMPOUND:
                    SessionDurationEstimator.RestCategory.ISOLATION;
            return new SessionDurationEstimator.ExerciseTiming(d.getSets(),d.getUnit(),d.getTargetMin(),d.getTargetMax(),
                    d.getCountingMode(),d.getRestSeconds(),category,null);
        }
    }
    public record Report(String policyVersion,String evidencePolicyVersion,String volumePolicyVersion,
            PersonalTrainingPolicy.ReviewStatus reviewStatus,List<Option> options,
            int availableOptions,boolean allocationEstablished,boolean timeFitEstablished,boolean canGenerate,boolean canSave){
        public Report{options=List.copyOf(options);}
    }
    // V50/V51 paired prescriptions and V21/V24/V25/V26 additional explicitly single-sided variants.
    private static final Set<String> PER_SIDE=Set.of("lungeBodyweightReverse","deadBugBodyweightAlternating",
            "sidePlankBodyweightKneeBent","oneArmDumbbellRowChestSupportedIncline","legCurlBandStandingSingleLeg",
            "oneArmDumbbellRowBenchSupported","splitSquatDumbbellStandard","gluteKickbackBodyweightQuadruped",
            "standingCalfRaiseBodyweightSingleLeg","sidePlankBodyweightForearm");
    // All remaining resistance codes in the beginner library have TOTAL prescriptions in V50/V51.
    // In particular iso-lateral machines are not automatically counted per side.
    private static CountingMode counting(Candidate c){
        boolean sideCompatible=c.laterality()==Laterality.UNILATERAL||c.laterality()==Laterality.ALTERNATING||c.laterality()==Laterality.ISO_LATERAL;
        if(PER_SIDE.contains(c.code()))return sideCompatible?CountingMode.PER_SIDE:null;
        if(BeginnerTemplateRequirements.reviewedVariantCodes().contains(c.code()))
            return c.laterality()==Laterality.UNILATERAL?null:CountingMode.TOTAL;
        return c.laterality()==Laterality.BILATERAL||c.laterality()==Laterality.NOT_APPLICABLE?CountingMode.TOTAL:null;
    }
    // These fixed-bodyweight movements can be too demanding despite compatible equipment.
    private static final Set<String> CAPACITY_REVIEW=Set.of("pullUpBodyweightPronatedMediumGrip",
            "pullUpBodyweightSupinatedMediumGrip","legRaiseCaptainChairKneesPelvicTilt");
    private static final Set<String> ACCESSORY_CODES=Set.of("chestFlyDumbbellFlat","chestFlyDumbbellIncline",
            "gluteKickbackBodyweightQuadruped","gluteBridgeBodyweightFloor");
    private static Function function(Candidate c){
        if(c.contraction()==ContractionType.ISOMETRIC)return Function.ISOMETRIC;
        if(c.category()==ExerciseCategory.CORE)return Function.CORE;
        if(ACCESSORY_CODES.contains(c.code()))return Function.ACCESSORY;
        return SessionDurationEstimator.restCategory(c.pattern())==SessionDurationEstimator.RestCategory.COMPOUND
                ?Function.COMPOUND:Function.ACCESSORY;
    }
    public static Report inspect(PersonalPlanningContext context,PersonalExerciseSelection.Report pool,PersonalVolumePolicy.Report volume){
        if(!PersonalPlanningReadiness.inspect(context).inputReady())throw new IllegalArgumentException("Complete planning context required");
        Objects.requireNonNull(pool);Objects.requireNonNull(volume);
        if(!PersonalExerciseSelection.POLICY_VERSION.equals(pool.policyVersion())||
                !PersonalExerciseSelection.REQUIREMENTS_VERSION.equals(pool.requirementsVersion())||
                !PersonalVolumePolicy.VERSION.equals(volume.policyVersion())||volume.focus()!=context.goal().trainingFocus())
            throw new IllegalArgumentException("Current compatible policies required");
        var options=pool.rankedCandidates().stream().map(c->evaluate(context,volume,c)).toList();
        return new Report(VERSION,PersonalTrainingPolicy.VERSION,PersonalVolumePolicy.VERSION,
                PersonalTrainingPolicy.ReviewStatus.INTERNAL_REVIEW_REQUIRED,options,
                (int)options.stream().filter(o->o.status()==Status.OPTION_AVAILABLE).count(),false,false,false,false);
    }
    private static Option evaluate(PersonalPlanningContext ctx,PersonalVolumePolicy.Report volume,Candidate c){
        if(c.status()!=PersonalExerciseSelection.Status.ELIGIBLE||c.requirements()==null||
                !ctx.inventory().containsAll(c.requirements())||ctx.excludedVariantCodes().contains(c.code()))
            throw new IllegalArgumentException("Incompatible candidate in ranked pool");
        if(c.category()!=ExerciseCategory.STRENGTH&&c.category()!=ExerciseCategory.CORE)
            return unavailable(c,Status.DEFERRED,Reason.NON_RESISTANCE_DEFERRED);
        if(volume.scope()!=PersonalVolumePolicy.Scope.MAIN_RESISTANCE||c.focusFit()!=Fit.MAIN)
            return unavailable(c,Status.DEFERRED,Reason.SUPPORT_DOSE_DEFERRED);
        if(volume.budget()==null||volume.budget().weeklyCeiling()<1||volume.budget().maximumSetsPerResistanceSession()<1)
            return unavailable(c,Status.REVIEW_REQUIRED,Reason.NO_VOLUME_BUDGET);
        var fn=function(c);var mode=counting(c);
        if(mode==null)return unavailable(c,Status.REVIEW_REQUIRED,Reason.COUNTING_MODE_UNREVIEWED);
        var unit=fn==Function.ISOMETRIC?Unit.SECONDS:Unit.REPETITIONS;
        if(!unit.name().equals(c.defaultUnit())||(c.contraction()!=ContractionType.DYNAMIC&&c.contraction()!=ContractionType.ISOMETRIC))
            return unavailable(c,Status.REVIEW_REQUIRED,Reason.UNIT_OR_CONTRACTION_UNREVIEWED);
        if(CAPACITY_REVIEW.contains(c.code()))return unavailable(c,Status.REVIEW_REQUIRED,Reason.CAPACITY_CONFIRMATION_REQUIRED);
        var focus=ctx.goal().trainingFocus();boolean beginner=ctx.experience()==ExperienceLevel.BEGINNER;
        // A small per-occurrence envelope, not extra sets for advanced experience or an allocation.
        int max=Math.min(focus==ProgramGoal.CONDITIONING||fn==Function.ISOMETRIC?1:2,
                Math.min(volume.budget().weeklyCeiling(),volume.budget().maximumSetsPerResistanceSession()));
        Band target;Integer rirMin=null,rirMax=null;int rest;
        if(unit==Unit.SECONDS){
            target=new Band(15,20);rest=60;
        }else{
            // Lower repetition strength option only for compound non-bodyweight movements with
            // an adjustable load in this exact-code reviewed pool; no %1RM or mandatory heavy load.
            boolean lowerStrength=focus==ProgramGoal.GENERAL_STRENGTH&&!beginner&&fn==Function.COMPOUND
                    &&mode==CountingMode.TOTAL&&!Set.of("airSquatBodyweight","pushUpKneesBodyweight").contains(c.code());
            target=fn==Function.CORE?(mode==CountingMode.PER_SIDE?new Band(6,8):new Band(8,12)):
                    mode==CountingMode.PER_SIDE?new Band(6,8):lowerStrength?new Band(6,10):
                    fn==Function.COMPOUND?new Band(8,12):new Band(10,15);
            if(c.code().equals("pushUpKneesBodyweight"))target=new Band(5,8);
            rirMin=beginner||focus==ProgramGoal.CONDITIONING?3:2;rirMax=4;
            rest=fn==Function.CORE?60:fn==Function.COMPOUND?(focus==ProgramGoal.GENERAL_STRENGTH?180:150):90;
        }
        var reasons=new ArrayList<>(List.of(Reason.LOAD_NOT_ESTABLISHED,Reason.TECHNIQUE_AND_COMFORT_REQUIRED));
        if(rirMin!=null)reasons.add(Reason.EFFORT_ESTIMATE_UNCERTAIN);
        return new Option(c.code(),Status.OPTION_AVAILABLE,fn,unit,mode,new Band(1,max),target,rirMin,rirMax,rest,null,reasons);
    }
    private static Option unavailable(Candidate c,Status s,Reason reason){
        return new Option(c.code(),s,null,null,null,null,null,null,null,null,null,List.of(reason));
    }
}
