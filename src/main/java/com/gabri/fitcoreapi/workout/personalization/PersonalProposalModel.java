package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.*;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription.*;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis;
import com.gabri.fitcoreapi.workout.service.WeeklyRecoveryAnalysis;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Detached immutable proposal DTOs. Never JPA entities, template imports or executed sessions. */
public final class PersonalProposalModel {
    private PersonalProposalModel(){}
    public static final String VERSION="personal-proposal-v1";
    public enum Origin { EXPLICIT_SELECTION }
    public enum State { DRAFT_WITH_BLOCKERS, DRAFT_REQUIRES_VALIDATION }
    public enum ActivityKind { RESISTANCE, MOBILITY }
    public enum Pending { AUTOMATIC_ALLOCATION, MUSCLE_COVERAGE_VALIDATION, CONCRETE_RECOVERY_ANALYSIS,
        INDEPENDENT_PLAN_VALIDATION, PROFESSIONAL_REVIEW, PERSISTENCE_AND_ACTIVATION }
    public record Provenance(Long userId,Long goalId,int goalVersion,int trainingProfileVersion,
            LocalDate evaluatedOn,ProgramGoal trainingFocus,Map<String,String> policies,String inputFingerprint){
        public Provenance{policies=Collections.unmodifiableMap(new TreeMap<>(policies));}
    }
    public record Dose(int sets,Unit unit,int min,int max,CountingMode countingMode,
            Integer rirMin,Integer rirMax,int restSeconds,BigDecimal targetLoadKg){
        static Dose from(TrainingPrescription d){
            return new Dose(d.getSets(),d.getUnit(),d.getTargetMin(),d.getTargetMax(),d.getCountingMode(),
                    d.getTargetRirMin(),d.getTargetRirMax(),d.getRestSeconds(),null);
        }
    }
    public record Exercise(int order,ActivityKind kind,String variantCode,String exerciseCode,String name,
                           Dose dose,List<PersonalExerciseSelection.GroupEvidence> groups,
                           List<PersonalExerciseSelection.Reason> candidateReasons,String instructions){
        public Exercise{groups=List.copyOf(groups);candidateReasons=List.copyOf(candidateReasons);}
    }
    public record Cardio(int order,Modality modality,Phase phase,Intensity intensity,int minSeconds,int maxSeconds,
                         BigDecimal targetDistanceMeters,String instructions){}
    public record Day(int position,WorkoutDayType dayType,List<Exercise> exercises,List<Cardio> cardio,
                      PersonalTimeFitPolicy.DayReport timing){
        public Day{exercises=List.copyOf(exercises);cardio=List.copyOf(cardio);}
    }
    public record Draft(String contractVersion,Origin origin,State state,Provenance provenance,String family,
                        List<Day> days,PersonalTimeFitPolicy.Report timeFit,List<Pending> pending,
                        boolean fullPlanValidated,boolean canSave,boolean canActivate){
        public Draft{days=List.copyOf(days);pending=List.copyOf(pending);}
    }
    public static Map<String,String> policies(){
        return Map.ofEntries(
            Map.entry("proposal",VERSION),Map.entry("context",PersonalPlanningContext.CONTRACT_VERSION),
            Map.entry("readiness",PersonalPlanningReadiness.POLICY_VERSION),Map.entry("alignment",PersonalGoalAlignment.POLICY_VERSION),
            Map.entry("candidates",PersonalExerciseSelection.POLICY_VERSION),Map.entry("requirements",PersonalExerciseSelection.REQUIREMENTS_VERSION),
            Map.entry("candidateCoverage",PersonalCandidateCoverage.POLICY_VERSION),Map.entry("cardioSelection",PersonalCardioSelection.POLICY_VERSION),
            Map.entry("trainingEvidence",PersonalTrainingPolicy.VERSION),Map.entry("volume",PersonalVolumePolicy.VERSION),
            Map.entry("prescription",PersonalPrescriptionPolicy.VERSION),Map.entry("resistanceStructure",PersonalWeeklyStructurePolicy.VERSION),
            Map.entry("cardioMobility",PersonalCardioMobilityPolicy.VERSION),Map.entry("mixedStructure",PersonalMixedStructurePolicy.VERSION),
            Map.entry("timeFit",PersonalTimeFitPolicy.VERSION),Map.entry("duration",SessionDurationEstimator.POLICY_VERSION),
            Map.entry("muscleAccounting",WeeklyTrainingAnalysis.POLICY_VERSION),Map.entry("recovery",WeeklyRecoveryAnalysis.POLICY_VERSION));
    }
    static Provenance provenance(PersonalPlanningContext ctx,String fingerprint){
        return new Provenance(ctx.userId(),ctx.goal().id(),ctx.goal().version(),ctx.trainingProfileVersion(),
                ctx.evaluatedOn(),ctx.goal().trainingFocus(),policies(),fingerprint);
    }
    /** TimeFit revalidates the selected skeleton, codes, exclusions, units and set counts before materialization. */
    static Draft materialize(PersonalCardioMobilityService.Result input,Provenance provenance,String family,
                             List<PersonalTimeFitPolicy.DayChoice> choices){
        var pres=input.input().input();var vol=pres.volume();var c=vol.candidates();
        var context=c.assessment().context();
        var time=PersonalTimeFitPolicy.inspect(context,c.selection(),vol.volume(),pres.prescriptions(),input.input().structures(),
                input.modalities(),input.mixedStructures(),family,choices);
        var candidates=new HashMap<String,PersonalExerciseSelection.Candidate>();
        c.selection().rankedCandidates().forEach(x->candidates.put(x.code(),x));
        var resistance=new HashMap<String,PersonalPrescriptionPolicy.Option>();
        pres.prescriptions().options().forEach(x->resistance.put(x.variantCode(),x));
        var mobility=new HashMap<String,PersonalCardioMobilityPolicy.MobilityOption>();
        input.modalities().mobility().forEach(x->mobility.put(x.variantCode(),x));
        var cardio=new EnumMap<Modality,PersonalCardioMobilityPolicy.CardioOption>(Modality.class);
        input.modalities().cardio().forEach(x->cardio.put(x.modality(),x));
        var byDay=new TreeMap<Integer,PersonalTimeFitPolicy.DayChoice>();choices.forEach(x->byDay.put(x.position(),x));
        var timings=new TreeMap<Integer,PersonalTimeFitPolicy.DayReport>();time.days().forEach(x->timings.put(x.position(),x));
        var days=new ArrayList<Day>();
        for(int position=1;position<=7;position++){
            var choice=byDay.get(position);var timing=timings.get(position);
            if(choice==null){days.add(new Day(position,WorkoutDayType.REST,List.of(),List.of(),null));continue;}
            int order=1;var exercises=new ArrayList<Exercise>();var blocks=new ArrayList<Cardio>();
            for(var r:choice.resistance()){
                var candidate=candidates.get(r.variantCode());
                exercises.add(exercise(order++,ActivityKind.RESISTANCE,candidate,Dose.from(resistance.get(r.variantCode()).withAllocatedSets(r.sets())),null));
            }
            for(var code:choice.mobility()){
                var option=mobility.get(code);
                exercises.add(exercise(order++,ActivityKind.MOBILITY,candidates.get(code),Dose.from(option.prescription()),option.instructions()));
            }
            if(choice.cardio()!=null)for(var block:cardio.get(choice.cardio()).blocks()){
                blocks.add(new Cardio(order++,choice.cardio(),block.phase(),block.intensity(),block.minSeconds(),block.maxSeconds(),null,block.instructions()));
            }
            days.add(new Day(position,timing.dayType(),exercises,blocks,timing));
        }
        var state=time.withinEstimatedLimits()&&time.basicAllocationChecksPassed()?State.DRAFT_REQUIRES_VALIDATION:State.DRAFT_WITH_BLOCKERS;
        return new Draft(VERSION,Origin.EXPLICIT_SELECTION,state,provenance,family,days,time,List.of(Pending.values()),false,false,false);
    }
    private static Exercise exercise(int order,ActivityKind kind,PersonalExerciseSelection.Candidate c,Dose dose,String instructions){
        return new Exercise(order,kind,c.code(),c.exerciseCode(),c.name(),dose,c.groups(),c.reasons(),instructions);
    }
}
