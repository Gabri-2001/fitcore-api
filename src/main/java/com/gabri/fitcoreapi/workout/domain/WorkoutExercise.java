package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "workout_exercises")
public class WorkoutExercise extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_day_id", nullable = false)
    private WorkoutDay workoutDay;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_variant_id", nullable = false)
    private ExerciseVariant exerciseVariant;

    @Column(nullable = false)
    private Integer sets;

    private Integer reps;

    @Column(name="target_duration_seconds")
    private Integer targetDurationSeconds;
    @Column(name="target_distance_meters",precision=12,scale=2)
    private java.math.BigDecimal targetDistanceMeters;

    @Column(name = "reps_max")
    private Integer repsMax;
    @Column(name = "target_duration_max_seconds")
    private Integer targetDurationMaxSeconds;
    @Column(name = "target_rir_min")
    private Integer targetRirMin;
    @Column(name = "target_rir_max")
    private Integer targetRirMax;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(name = "counting_mode", length = 24, nullable = false)
    private TrainingPrescription.CountingMode countingMode = TrainingPrescription.CountingMode.TOTAL;
    public TrainingPrescription.CountingMode getCountingMode() { return countingMode; }

    public void configureCountingMode(TrainingPrescription.CountingMode mode) {
        var selected = mode == null ? TrainingPrescription.CountingMode.TOTAL : mode;
        if (selected == TrainingPrescription.CountingMode.PER_SIDE) {
            var laterality = exerciseVariant.getLaterality();
            if (laterality != com.gabri.fitcoreapi.exercise.domain.Laterality.UNILATERAL &&
                laterality != com.gabri.fitcoreapi.exercise.domain.Laterality.ALTERNATING &&
                laterality != com.gabri.fitcoreapi.exercise.domain.Laterality.ISO_LATERAL)
                throw new IllegalArgumentException("La variante no admite objetivos por lado");
            if (targetDistanceMeters != null)
                throw new IllegalArgumentException("La distancia por lado no está soportada");
        }
        countingMode = selected;
    }

    @Column(name = "rest_seconds")
    private Integer restSeconds;

    @Column(name = "exercise_order", nullable = false)
    private Integer exerciseOrder;

    @Column(name="execution_instructions",length=1000)
    private String executionInstructions;
    @Column(name="requirement_notes",length=500)
    private String requirementNotes;

    public String getExecutionInstructions() { return executionInstructions; }
    public String getRequirementNotes() { return requirementNotes; }
    public void configureExecutionCues(String instructions,String requirements) {
        this.executionInstructions=WorkoutDayTemplate.optionalText(instructions,1000);
        this.requirementNotes=WorkoutDayTemplate.optionalText(requirements,500);
    }

    protected WorkoutExercise() {
    }

    public WorkoutExercise(ExerciseVariant exerciseVariant, Integer sets, Integer reps, Integer restSeconds, Integer exerciseOrder) {
        this.exerciseVariant = exerciseVariant;
        this.sets = sets;
        this.reps = reps;
        this.restSeconds = restSeconds;
        this.exerciseOrder = exerciseOrder;
    }

    public WorkoutExercise(ExerciseVariant variant, Integer sets, Integer reps,
            Integer restSeconds, Integer order, Integer targetDurationSeconds,
            java.math.BigDecimal targetDistanceMeters) {
        this(variant, sets, reps, restSeconds, order);
        this.targetDurationSeconds = targetDurationSeconds;
        this.targetDistanceMeters = targetDistanceMeters;
    }
    public Integer getTargetDurationSeconds() { return targetDurationSeconds; }
    public java.math.BigDecimal getTargetDistanceMeters() { return targetDistanceMeters; }

    public Integer getRepsMax() { return repsMax; }
    public Integer getTargetDurationMaxSeconds() { return targetDurationMaxSeconds; }
    public Integer getTargetRirMin() { return targetRirMin; }
    public Integer getTargetRirMax() { return targetRirMax; }

    /** Legacy fixed targets remain unchanged; optional maxima and RIR are planned only. */
    public void configureTargetExtensions(Integer repsMax, Integer durationMax,
            Integer rirMin, Integer rirMax) {
        if (repsMax != null && (reps == null || reps < 1 || repsMax < reps ||
                targetDurationSeconds != null || durationMax != null))
            throw new IllegalArgumentException("Rango de repeticiones no válido");
        if (durationMax != null && (targetDurationSeconds == null || targetDurationSeconds < 1 ||
                durationMax < targetDurationSeconds || reps != null || repsMax != null))
            throw new IllegalArgumentException("Rango de duración no válido");
        if ((rirMin == null) != (rirMax == null) ||
                (rirMin != null && (reps == null || reps < 1 || targetDurationSeconds != null ||
                        rirMin < 0 || rirMax > 10 || rirMax < rirMin)))
            throw new IllegalArgumentException("Rango de RIR objetivo no válido");
        // A degenerate range is a fixed target, not a separate prescription.
        // Validate first so incompatible or inverted inputs are never hidden.
        this.repsMax = java.util.Objects.equals(reps, repsMax) ? null : repsMax;
        this.targetDurationMaxSeconds = java.util.Objects.equals(targetDurationSeconds, durationMax) ? null : durationMax;
        this.targetRirMin = rirMin;
        this.targetRirMax = rirMax;
    }

    public boolean hasExtendedTargets() {
        return repsMax != null || targetDurationMaxSeconds != null || targetRirMin != null || countingMode == TrainingPrescription.CountingMode.PER_SIDE;
    }

    public WorkoutExercise copyPrescription() {
        var copy = new WorkoutExercise(exerciseVariant, sets, reps, restSeconds,
                exerciseOrder, targetDurationSeconds, targetDistanceMeters);
        copy.configureTargetExtensions(repsMax, targetDurationMaxSeconds, targetRirMin, targetRirMax);
        copy.configureCountingMode(countingMode);
        copy.configureExecutionCues(executionInstructions,requirementNotes);
        return copy;
    }

    public void setWorkoutDay(WorkoutDay workoutDay) {
        this.workoutDay = workoutDay;
    }

    public WorkoutDay getWorkoutDay() {
        return workoutDay;
    }

    public ExerciseVariant getExerciseVariant() {
        return exerciseVariant;
    }

    public Integer getSets() {
        return sets;
    }

    public Integer getReps() {
        return reps;
    }

    public Integer getRestSeconds() {
        return restSeconds;
    }

    public Integer getExerciseOrder() {
        return exerciseOrder;
    }

    public void changeOrder(Integer exerciseOrder) {
        if (exerciseOrder == null || exerciseOrder < 1) {
            throw new IllegalArgumentException("Exercise order must be greater than zero");
        }
        if (workoutDay != null && !java.util.Objects.equals(this.exerciseOrder,exerciseOrder) &&
                (workoutDay.isCircuitStation(this.exerciseOrder) || workoutDay.isCircuitStation(exerciseOrder)))
            throw new IllegalArgumentException("Circuit station order requires a full plan revision");
        this.exerciseOrder = exerciseOrder;
    }

    public void updatePrescription(ExerciseVariant exerciseVariant, Integer sets, Integer reps, Integer restSeconds) {
        if (workoutDay != null && workoutDay.isCircuitStation(exerciseOrder))
            CircuitRules.validateStation(sets,restSeconds);
        if(!java.util.Objects.equals(this.exerciseVariant,exerciseVariant))configureExecutionCues(null,null);
        this.exerciseVariant = exerciseVariant;
        this.sets = sets;
        this.reps = reps;
        this.restSeconds = restSeconds;
        // The legacy fixed-target mutator is not a ranged prescription editor.
        configureTargetExtensions(null, null, null, null);
        countingMode = TrainingPrescription.CountingMode.TOTAL;
    }
}
