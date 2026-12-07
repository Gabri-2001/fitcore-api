package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.exercise.domain.ContractionType;
import com.gabri.fitcoreapi.exercise.domain.EvidenceLevel;
import com.gabri.fitcoreapi.exercise.domain.ExerciseCategory;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.muscle.domain.MuscleRole;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import java.util.*;

/**
 * Pure planned-dose analysis. Inputs are resolved occurrences, not catalogue alternatives or logs.
 * No database access, user physiology, load prediction or medical/sports approval.
 */
public final class WeeklyTrainingAnalysis {
    private WeeklyTrainingAnalysis() {}
    public static final String POLICY_VERSION = "weekly-dose-v2";
    public static final double SECONDARY_WEIGHT = 0.5;

    public record Activation(String muscleCode, MuscleGroup group, MuscleRole role,
                             EvidenceLevel evidence, Integer mappingVersion, boolean visualOnly, boolean active) {
        public Activation {
            if (muscleCode == null || muscleCode.isBlank()) throw new IllegalArgumentException("Muscle code required");
            Objects.requireNonNull(group);
            Objects.requireNonNull(role);
        }
        boolean usable() { return active && !visualOnly; }
        // V13 marks these regions visual-only, but the catalogue explicitly assigns
        // exercise roles to them. Use only as group evidence, never individual muscles.
        public boolean groupOnly() {
            return active && visualOnly && switch(group) {
                case CHEST -> Set.of("PECTORAL_UPPER","PECTORAL_MIDDLE","PECTORAL_LOWER").contains(muscleCode);
                case HAMSTRINGS -> muscleCode.equals("HAMSTRINGS_REGION");
                default -> false;
            };
        }
        public boolean usableForGroup() { return usable() || groupOnly(); }
        public boolean uncertain() { return evidence != EvidenceLevel.HIGH && evidence != EvidenceLevel.MEDIUM; }
    }

    /** Effective sets already reflect circuit rounds. PER_SIDE affects dose, never logical set count. */
    public record ExerciseDose(int stepOrder, String variantCode, ExerciseCategory category,
            ContractionType contraction, int sets, TrainingPrescription.Unit unit,
            int targetMin, int targetMax, TrainingPrescription.CountingMode countingMode,
            boolean circuitStation, List<Activation> activations, Integer rirMin, Integer rirMax) {
        public ExerciseDose(int stepOrder, String variantCode, ExerciseCategory category,
                ContractionType contraction, int sets, TrainingPrescription.Unit unit,
                int targetMin, int targetMax, TrainingPrescription.CountingMode countingMode,
                boolean circuitStation, List<Activation> activations) {
            this(stepOrder,variantCode,category,contraction,sets,unit,targetMin,targetMax,countingMode,circuitStation,activations,null,null);
        }
        public ExerciseDose {
            if (stepOrder < 1 || variantCode == null || variantCode.isBlank() || sets < 1
                    || targetMin < 1 || targetMax < targetMin)
                throw new IllegalArgumentException("Invalid exercise occurrence");
            Objects.requireNonNull(category);
            Objects.requireNonNull(unit);
            Objects.requireNonNull(countingMode);
            activations = List.copyOf(activations);
            if ((rirMin==null)!=(rirMax==null) || (rirMin!=null && (unit!=TrainingPrescription.Unit.REPETITIONS
                    || rirMin<0 || rirMax>10 || rirMax<rirMin)))
                throw new IllegalArgumentException("Invalid planned RIR range");
        }
        boolean resistance() { return category == ExerciseCategory.STRENGTH || category == ExerciseCategory.CORE; }
        long target(boolean max) {
            return Math.multiplyExact(Math.multiplyExact((long)sets, max ? targetMax : targetMin),
                    countingMode == TrainingPrescription.CountingMode.PER_SIDE ? 2L : 1L);
        }
    }

    public record CardioDose(int stepOrder, CardioPrescription.Modality modality, CardioPrescription.Phase phase,
                            CardioPrescription.Intensity intensity, int minSeconds, int maxSeconds) {
        public CardioDose {
            if (stepOrder < 1 || minSeconds < 1 || maxSeconds < minSeconds)
                throw new IllegalArgumentException("Invalid cardio occurrence");
            Objects.requireNonNull(modality); Objects.requireNonNull(phase); Objects.requireNonNull(intensity);
        }
    }

    /** Blocked days are excluded as whole occurrences, never presented as runnable partial circuits. */
    public record DayInput(int dayIndex, WorkoutDayType dayType, boolean included,
                           List<ExerciseDose> exercises, List<CardioDose> cardio) {
        public DayInput {
            if (dayIndex < 1 || dayIndex > 7) throw new IllegalArgumentException("Week position must be 1–7");
            Objects.requireNonNull(dayType);
            exercises = List.copyOf(exercises); cardio = List.copyOf(cardio);
            boolean empty = exercises.isEmpty() && cardio.isEmpty();
            if ((!included || dayType == WorkoutDayType.REST) && !empty)
                throw new IllegalArgumentException("Excluded/rest days cannot contribute dose");
            if (included && dayType != WorkoutDayType.REST && empty)
                throw new IllegalArgumentException("Included active day requires activity");
            var orders = new HashSet<Integer>();
            for (var e : exercises) if (!orders.add(e.stepOrder())) throw new IllegalArgumentException("Duplicate step");
            for (var c : cardio) if (!orders.add(c.stepOrder())) throw new IllegalArgumentException("Duplicate step");
        }
    }

    public record Range(long min, long max) {
        public Range {
            if (min < 0 || max < min) throw new IllegalArgumentException("Invalid range");
        }
        Range plus(long low, long high) { return new Range(Math.addExact(min,low),Math.addExact(max,high)); }
    }
    public record Exposure(String code, long primarySets, long secondarySets, long stabilizerSets,
                           double estimatedWeightedSets) {}
    public record CardioBreakdown(CardioPrescription.Modality modality, CardioPrescription.Phase phase,
                                 CardioPrescription.Intensity intensity, Range durationSeconds) {}
    public enum MappingIssueCode { NO_USABLE_ACTIVATION, NO_PRIMARY_OR_SECONDARY, GROUP_ONLY_REGION, UNCERTAIN_EVIDENCE, UNKNOWN_MAPPING_VERSION }
    public record MappingIssue(int dayIndex, int stepOrder, String variantCode, MappingIssueCode code) {}

    /** Four disjoint exercise-set buckets. Isometric sets are a subset, never an additional bucket. */
    public record Summary(long conventionalResistanceSets, long circuitStationSets, long mobilitySets, long otherExerciseSets,
            long totalExerciseSets, long isometricSets, Range exerciseRepetitions, Range timedExerciseSeconds,
            Range cardioSeconds, List<CardioBreakdown> cardioBreakdown, List<Exposure> muscles, List<Exposure> muscleGroups,
            boolean selectionComplete, boolean noDetectedMissingMuscleMappings, boolean noDetectedMissingGroupMappings, List<MappingIssue> mappingIssues,
            List<Integer> mappingVersions) {}
    public record DayResult(int dayIndex, WorkoutDayType dayType, boolean included, Summary summary) {}
    public record Report(String policyVersion, double secondaryWeight, int scheduledActiveDays, int includedActiveDays,
                         Summary weekly, List<DayResult> days, WeeklyRecoveryAnalysis.Report recovery) {}

    public static Report analyze(List<DayInput> input) {
        var days = List.copyOf(input).stream().sorted(Comparator.comparingInt(DayInput::dayIndex)).toList();
        if (days.size() != 7) throw new IllegalArgumentException("Exactly seven relative positions required");
        for (int i=0;i<7;i++) if (days.get(i).dayIndex() != i+1)
            throw new IllegalArgumentException("Week positions must be unique and contiguous");
        var results = days.stream().map(d -> new DayResult(d.dayIndex(),d.dayType(),d.included(),summarize(List.of(d)))).toList();
        return new Report(POLICY_VERSION,SECONDARY_WEIGHT,
                (int)days.stream().filter(d->d.dayType()!=WorkoutDayType.REST).count(),
                (int)days.stream().filter(d->d.included()&&d.dayType()!=WorkoutDayType.REST).count(),
                summarize(days),results,WeeklyRecoveryAnalysis.analyze(days,results));
    }

    private record CardioKey(CardioPrescription.Modality modality, CardioPrescription.Phase phase,
                             CardioPrescription.Intensity intensity) {}
    private static final Comparator<CardioKey> CARDIO_ORDER = Comparator.comparing(CardioKey::modality)
            .thenComparing(CardioKey::phase).thenComparing(CardioKey::intensity);
    private static final Range ZERO = new Range(0,0);
    private static final class Tally {
        long primary, secondary, stabilizer;
        void add(MuscleRole role, long sets) {
            switch(role) {
                case PRIMARY -> primary = Math.addExact(primary,sets);
                case SECONDARY -> secondary = Math.addExact(secondary,sets);
                case STABILIZER -> stabilizer = Math.addExact(stabilizer,sets);
            }
        }
        Exposure result(String code) { return new Exposure(code,primary,secondary,stabilizer,primary+SECONDARY_WEIGHT*secondary); }
    }

    private static Summary summarize(List<DayInput> days) {
        long resistance=0,circuit=0,mobility=0,other=0,isometric=0,total=0;
        Range reps=ZERO,timed=ZERO,cardio=ZERO;
        var byCardio=new TreeMap<CardioKey,Range>(CARDIO_ORDER);
        var muscles=new TreeMap<String,Tally>();
        var groups=new TreeMap<String,Tally>();
        var issues=new ArrayList<MappingIssue>();
        var versions=new TreeSet<Integer>();
        boolean selectionComplete=true;
        for(var day:days) {
            selectionComplete &= day.included();
            for(var e:day.exercises()) {
                long sets=e.sets();
                total=Math.addExact(total,sets);
                if(e.circuitStation()) circuit=Math.addExact(circuit,sets);
                else if(e.category()==ExerciseCategory.MOBILITY) mobility=Math.addExact(mobility,sets);
                else if(e.resistance()) resistance=Math.addExact(resistance,sets);
                else other=Math.addExact(other,sets);
                if(e.contraction()==ContractionType.ISOMETRIC) isometric=Math.addExact(isometric,sets);
                if(e.unit()==TrainingPrescription.Unit.REPETITIONS) reps=reps.plus(e.target(false),e.target(true));
                else timed=timed.plus(e.target(false),e.target(true));

                // Muscle dose concerns resistance/core work, including resistance circuit stations.
                // Mobility, sport-specific and cardio activity are not treated as hypertrophy sets.
                if(!e.resistance()) continue;
                var usable=e.activations().stream().filter(Activation::usableForGroup).toList();
                if(usable.stream().anyMatch(Activation::groupOnly)) issue(issues,day,e,MappingIssueCode.GROUP_ONLY_REGION);
                if(usable.isEmpty()) issue(issues,day,e,MappingIssueCode.NO_USABLE_ACTIVATION);
                else if(usable.stream().noneMatch(a->a.role()!=MuscleRole.STABILIZER))
                    issue(issues,day,e,MappingIssueCode.NO_PRIMARY_OR_SECONDARY);
                if(usable.stream().anyMatch(Activation::uncertain)) issue(issues,day,e,MappingIssueCode.UNCERTAIN_EVIDENCE);
                if(usable.stream().anyMatch(a->a.mappingVersion()==null||a.mappingVersion()<1))
                    issue(issues,day,e,MappingIssueCode.UNKNOWN_MAPPING_VERSION);
                usable.stream().map(Activation::mappingVersion).filter(v->v!=null&&v>0).forEach(versions::add);

                // One contribution per occurrence and anatomical code/group; strongest role wins.
                var occurrenceMuscles=new TreeMap<String,MuscleRole>();
                var occurrenceGroups=new TreeMap<String,MuscleRole>();
                for(var a:usable) {
                    if(a.usable()) occurrenceMuscles.merge(a.muscleCode(),a.role(),WeeklyTrainingAnalysis::stronger);
                    occurrenceGroups.merge(a.group().name(),a.role(),WeeklyTrainingAnalysis::stronger);
                }
                addExposure(muscles,occurrenceMuscles,sets);
                addExposure(groups,occurrenceGroups,sets);
            }
            for(var c:day.cardio()) {
                cardio=cardio.plus(c.minSeconds(),c.maxSeconds());
                var key=new CardioKey(c.modality(),c.phase(),c.intensity());
                byCardio.put(key,byCardio.getOrDefault(key,ZERO).plus(c.minSeconds(),c.maxSeconds()));
            }
        }
        boolean groupMappingsPresent=selectionComplete&&issues.stream().noneMatch(i->
                i.code()==MappingIssueCode.NO_USABLE_ACTIVATION||i.code()==MappingIssueCode.NO_PRIMARY_OR_SECONDARY);
        boolean muscleMappingsPresent=groupMappingsPresent&&issues.stream().noneMatch(i->i.code()==MappingIssueCode.GROUP_ONLY_REGION);
        return new Summary(resistance,circuit,mobility,other,total,isometric,reps,timed,cardio,
                byCardio.entrySet().stream().map(x->new CardioBreakdown(x.getKey().modality(),x.getKey().phase(),x.getKey().intensity(),x.getValue())).toList(),
                exposures(muscles),exposures(groups),selectionComplete,muscleMappingsPresent,groupMappingsPresent,List.copyOf(issues),List.copyOf(versions));
    }
    private static void issue(List<MappingIssue> issues,DayInput day,ExerciseDose e,MappingIssueCode code) {
        issues.add(new MappingIssue(day.dayIndex(),e.stepOrder(),e.variantCode(),code));
    }
    private static int rank(MuscleRole role) {
        return switch(role) {case PRIMARY -> 3;case SECONDARY -> 2;case STABILIZER -> 1;};
    }
    private static MuscleRole stronger(MuscleRole a,MuscleRole b) { return rank(a)>=rank(b)?a:b; }
    private static void addExposure(Map<String,Tally> aggregate,Map<String,MuscleRole> occurrence,long sets) {
        occurrence.forEach((code,role)->aggregate.computeIfAbsent(code,k->new Tally()).add(role,sets));
    }
    private static List<Exposure> exposures(Map<String,Tally> totals) {
        return totals.entrySet().stream().map(e->e.getValue().result(e.getKey())).toList();
    }
}
