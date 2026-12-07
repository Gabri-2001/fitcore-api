package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.OneToMany;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "workout_session_exercises")
public class WorkoutSessionExercise extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_session_id", nullable = false)
    private WorkoutSession workoutSession;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workout_exercise_id")
    private WorkoutExercise workoutExercise;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_variant_id", nullable = false)
    private ExerciseVariant exerciseVariant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workout_session_circuit_id")
    private WorkoutSessionCircuit circuit;

    @Column(nullable = false)
    private boolean completed;

    @Column(name = "rest_seconds", nullable = false)
    private Integer restSeconds;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "counting_mode", length = 24, nullable = false)
    private TrainingPrescription.CountingMode countingMode = TrainingPrescription.CountingMode.TOTAL;
    public TrainingPrescription.CountingMode getCountingMode() { return countingMode; }

    @Column(name = "has_prescription_snapshot", nullable = false)
    private boolean hasPrescriptionSnapshot;

    @Column(name = "snapshot_exercise_order")
    private Integer plannedExerciseOrder;
    @Column(name = "snapshot_sets")
    private Integer plannedSets;
    @Column(name = "snapshot_reps")
    private Integer plannedReps;
    @Column(name = "snapshot_reps_max")
    private Integer plannedRepsMax;
    @Column(name = "snapshot_duration_seconds")
    private Integer plannedDurationSeconds;
    @Column(name = "snapshot_duration_max_seconds")
    private Integer plannedDurationMaxSeconds;
    @Column(name = "snapshot_rir_min")
    private Integer plannedRirMin;
    @Column(name = "snapshot_rir_max")
    private Integer plannedRirMax;
    @Column(name = "snapshot_distance_meters", precision = 12, scale = 2)
    private BigDecimal plannedDistanceMeters;
    @Column(name = "snapshot_rest_seconds")
    private Integer plannedRestSeconds;

    @Column(name="snapshot_execution_instructions",length=1000)
    private String plannedExecutionInstructions;
    @Column(name="snapshot_requirement_notes",length=500)
    private String plannedRequirementNotes;
    public String getPlannedExecutionInstructions(){return plannedExecutionInstructions;}
    public String getPlannedRequirementNotes(){return plannedRequirementNotes;}

    public Integer getPlannedExerciseOrder() { return hasPrescriptionSnapshot ? plannedExerciseOrder : workoutExercise == null ? null : workoutExercise.getExerciseOrder(); }
    public Integer getPlannedSets() { return hasPrescriptionSnapshot ? plannedSets : workoutExercise == null ? null : workoutExercise.getSets(); }
    public Integer getPlannedReps() { return hasPrescriptionSnapshot ? plannedReps : workoutExercise == null ? null : workoutExercise.getReps(); }
    public Integer getPlannedRepsMax() { return hasPrescriptionSnapshot ? plannedRepsMax : workoutExercise == null ? null : workoutExercise.getRepsMax(); }
    public Integer getPlannedDurationSeconds() { return hasPrescriptionSnapshot ? plannedDurationSeconds : workoutExercise == null ? null : workoutExercise.getTargetDurationSeconds(); }
    public Integer getPlannedDurationMaxSeconds() { return hasPrescriptionSnapshot ? plannedDurationMaxSeconds : workoutExercise == null ? null : workoutExercise.getTargetDurationMaxSeconds(); }
    public Integer getPlannedRirMin() { return hasPrescriptionSnapshot ? plannedRirMin : workoutExercise == null ? null : workoutExercise.getTargetRirMin(); }
    public Integer getPlannedRirMax() { return hasPrescriptionSnapshot ? plannedRirMax : workoutExercise == null ? null : workoutExercise.getTargetRirMax(); }
    public BigDecimal getPlannedDistanceMeters() { return hasPrescriptionSnapshot ? plannedDistanceMeters : workoutExercise == null ? null : workoutExercise.getTargetDistanceMeters(); }
    public Integer getPlannedRestSeconds() { return hasPrescriptionSnapshot ? plannedRestSeconds : workoutExercise == null ? null : workoutExercise.getRestSeconds(); }

    @Column(name = "performed_sets")
    private Integer performedSets;

    @Column(name = "performed_reps")
    private Integer performedReps;

    @Column(name = "performed_weight_kg", precision = 8, scale = 2)
    private BigDecimal performedWeightKg;

    @Column(name = "performed_duration_minutes")
    private Integer performedDurationMinutes;

    @Column(name = "estimated_calories_burned", precision = 8, scale = 2)
    private BigDecimal estimatedCaloriesBurned;

    @Column(length = 1500)
    private String notes;

    @OneToMany(mappedBy = "workoutSessionExercise", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ExerciseSetLog> setLogs = new ArrayList<>();

    protected WorkoutSessionExercise() {
    }

    public WorkoutSessionExercise(
            WorkoutExercise workoutExercise,
            ExerciseVariant exerciseVariant,
            Integer restSeconds,
            boolean completed,
            Integer performedSets,
            Integer performedReps,
            BigDecimal performedWeightKg,
            Integer performedDurationMinutes,
            BigDecimal estimatedCaloriesBurned,
            String notes
    ) {
        this.workoutExercise = workoutExercise;
        if (workoutExercise != null && workoutExercise.getCountingMode() != null)
            this.countingMode = workoutExercise.getCountingMode();
        if (workoutExercise != null) {
            this.hasPrescriptionSnapshot = true;
            this.plannedExerciseOrder = workoutExercise.getExerciseOrder();
            this.plannedSets = workoutExercise.getSets();
            this.plannedReps = workoutExercise.getReps();
            this.plannedRepsMax = workoutExercise.getRepsMax();
            this.plannedDurationSeconds = workoutExercise.getTargetDurationSeconds();
            this.plannedDurationMaxSeconds = workoutExercise.getTargetDurationMaxSeconds();
            this.plannedRirMin = workoutExercise.getTargetRirMin();
            this.plannedRirMax = workoutExercise.getTargetRirMax();
            this.plannedDistanceMeters = workoutExercise.getTargetDistanceMeters();
            this.plannedRestSeconds = workoutExercise.getRestSeconds();
            this.plannedExecutionInstructions=workoutExercise.getExecutionInstructions();
            this.plannedRequirementNotes=workoutExercise.getRequirementNotes();
        }
        this.exerciseVariant = exerciseVariant;
        this.restSeconds = restSeconds == null ? 90 : restSeconds;
        this.completed = completed;
        this.performedSets = performedSets;
        this.performedReps = performedReps;
        this.performedWeightKg = performedWeightKg;
        this.performedDurationMinutes = performedDurationMinutes;
        this.estimatedCaloriesBurned = estimatedCaloriesBurned;
        this.notes = notes;
    }

    static WorkoutSessionExercise circuitStation(WorkoutExercise planned, WorkoutSessionCircuit circuit) {
        java.util.Objects.requireNonNull(planned.getExerciseVariant(), "Circuit station needs a variant");
        CircuitRules.validateStation(planned.getSets(),planned.getRestSeconds());
        if (!circuit.contains(planned.getExerciseOrder()))
            throw new IllegalArgumentException("Station outside circuit");
        var station = new WorkoutSessionExercise(planned,planned.getExerciseVariant(),0,
                false,0,0,null,null,null,null);
        station.circuit = circuit;
        station.plannedSets = circuit.getRounds();
        String mode = "BODYWEIGHT".equals(planned.getExerciseVariant().getResistanceSource())
                ? "BODYWEIGHT" : "EXTERNAL_LOAD";
        for (int round=1; round<=circuit.getRounds(); round++) {
            var log = new ExerciseSetLog(station,round,null,null,null,null,false,null);
            log.updateMetrics(null,null,null,null,mode);
            station.addSetLog(log);
        }
        return station;
    }

    public WorkoutSessionCircuit getCircuit() { return circuit; }

    public void setWorkoutSession(WorkoutSession workoutSession) {
        this.workoutSession = workoutSession;
    }

    public WorkoutSession getWorkoutSession() {
        return workoutSession;
    }

    public WorkoutExercise getWorkoutExercise() {
        return workoutExercise;
    }

    public ExerciseVariant getExerciseVariant() { return exerciseVariant; }

    public boolean isExtra() { return workoutExercise == null; }

    public List<ExerciseSetLog> getSetLogs() { return setLogs; }

    public void addSetLog(ExerciseSetLog setLog) {
        setLogs.add(setLog);
    }

    public void removeSetLog(ExerciseSetLog setLog) {
        setLogs.remove(setLog);
    }

    public boolean isCompleted() {
        return completed;
    }

    public Integer getRestSeconds() {
        return restSeconds;
    }

    public void updateRestSeconds(Integer restSeconds) {
        if (circuit != null && !Integer.valueOf(0).equals(restSeconds))
            throw new IllegalArgumentException("Circuit stations use circuit-owned rest");
        if (restSeconds == null || restSeconds < 0 || restSeconds > 3600) {
            throw new IllegalArgumentException("Rest duration must be between 0 and 3600 seconds");
        }
        this.restSeconds = restSeconds;
    }

    public Integer getPerformedSets() {
        return performedSets;
    }

    public Integer getPerformedReps() {
        return performedReps;
    }

    public BigDecimal getPerformedWeightKg() {
        return performedWeightKg;
    }

    public Integer getPerformedDurationMinutes() {
        return performedDurationMinutes;
    }

    public BigDecimal getEstimatedCaloriesBurned() {
        return estimatedCaloriesBurned;
    }

    public String getNotes() {
        return notes;
    }

    public void update(
            boolean completed,
            Integer performedSets,
            Integer performedReps,
            BigDecimal performedWeightKg,
            Integer performedDurationMinutes,
            BigDecimal estimatedCaloriesBurned,
            String notes
    ) {
        this.completed = completed;
        this.performedSets = performedSets;
        this.performedReps = performedReps;
        this.performedWeightKg = performedWeightKg;
        this.performedDurationMinutes = performedDurationMinutes;
        this.estimatedCaloriesBurned = estimatedCaloriesBurned;
        this.notes = notes;
    }

    public void synchronizeSetSummary() {
        if (setLogs.isEmpty()) {
            performedSets = 0;
            performedReps = 0;
            performedWeightKg = null;
            completed = false;
            return;
        }
        List<ExerciseSetLog> completedLogs = setLogs.stream().filter(ExerciseSetLog::isCompleted).toList();
        performedSets = completedLogs.size();
        boolean hasReps = completedLogs.stream().anyMatch(log -> log.getReps() != null);
        performedReps = hasReps ? completedLogs.stream().filter(log -> log.getReps() != null)
                .mapToInt(log -> Math.toIntExact(log.totalRepetitions())).sum() : null;
        // Do not show historical bodyweight kg (or lastre) as external load.
        performedWeightKg = completedLogs.stream()
                .filter(log -> "EXTERNAL_LOAD".equals(log.getLoadMode())
                        && (exerciseVariant == null ||
                            !"BODYWEIGHT".equals(exerciseVariant.getResistanceSource())))
                .map(ExerciseSetLog::getWeight).filter(java.util.Objects::nonNull)
                .max(BigDecimal::compareTo).orElse(null);
        completed = !completedLogs.isEmpty() && completedLogs.size() == setLogs.size();
    }
}
