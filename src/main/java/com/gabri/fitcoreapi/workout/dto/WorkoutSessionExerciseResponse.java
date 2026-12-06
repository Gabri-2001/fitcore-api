package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutSessionExercise;

import java.math.BigDecimal;

public class WorkoutSessionExerciseResponse {

    private Long id;
    private Long workoutExerciseId;
    private String exerciseVariantCode;
    private boolean extra;
    private boolean completed;
    private Integer restSeconds;
    private Integer performedSets;
    private Integer performedReps;
    private BigDecimal performedWeightKg;
    private Integer performedDurationMinutes;
    private BigDecimal estimatedCaloriesBurned;
    private String notes;
    private com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode countingMode;
    public com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode getCountingMode() { return countingMode; }
    private Long circuitId;
    public Long getCircuitId() { return circuitId; }
    private Integer plannedExerciseOrder;
    private Integer plannedSets;
    private BigDecimal plannedDistanceMeters;
    private Integer plannedRestSeconds;
    private Integer plannedReps;
    private Integer plannedRepsMax;
    private Integer plannedDurationSeconds;
    private Integer plannedDurationMaxSeconds;
    private Integer plannedRirMin;
    private Integer plannedRirMax;
    private String plannedExecutionInstructions;
    private String plannedRequirementNotes;
    public String getPlannedExecutionInstructions(){return plannedExecutionInstructions;}
    public String getPlannedRequirementNotes(){return plannedRequirementNotes;}

    public WorkoutSessionExerciseResponse(
            Long id,
            Long workoutExerciseId,
            String exerciseVariantCode,
            boolean extra,
            boolean completed,
            Integer restSeconds,
            Integer performedSets,
            Integer performedReps,
            BigDecimal performedWeightKg,
            Integer performedDurationMinutes,
            BigDecimal estimatedCaloriesBurned,
            String notes
    ) {
        this.id = id;
        this.workoutExerciseId = workoutExerciseId;
        this.exerciseVariantCode = exerciseVariantCode;
        this.extra = extra;
        this.completed = completed;
        this.restSeconds = restSeconds;
        this.performedSets = performedSets;
        this.performedReps = performedReps;
        this.performedWeightKg = performedWeightKg;
        this.performedDurationMinutes = performedDurationMinutes;
        this.estimatedCaloriesBurned = estimatedCaloriesBurned;
        this.notes = notes;
    }

    public static WorkoutSessionExerciseResponse from(WorkoutSessionExercise sessionExercise) {
        var response = new WorkoutSessionExerciseResponse(
                sessionExercise.getId(),
                sessionExercise.getWorkoutExercise() == null ? null : sessionExercise.getWorkoutExercise().getId(),
                sessionExercise.getExerciseVariant().getCode(),
                sessionExercise.isExtra(),
                sessionExercise.isCompleted(),
                sessionExercise.getRestSeconds(),
                sessionExercise.getPerformedSets(),
                sessionExercise.getPerformedReps(),
                sessionExercise.getPerformedWeightKg(),
                sessionExercise.getPerformedDurationMinutes(),
                sessionExercise.getEstimatedCaloriesBurned(),
                sessionExercise.getNotes()
        );
        response.circuitId = sessionExercise.getCircuit()==null?null:sessionExercise.getCircuit().getId();
        response.countingMode = sessionExercise.getCountingMode();
        response.plannedExerciseOrder = sessionExercise.getPlannedExerciseOrder();
        response.plannedSets = sessionExercise.getPlannedSets();
        response.plannedReps = sessionExercise.getPlannedReps();
        response.plannedRepsMax = sessionExercise.getPlannedRepsMax();
        response.plannedDurationSeconds = sessionExercise.getPlannedDurationSeconds();
        response.plannedDurationMaxSeconds = sessionExercise.getPlannedDurationMaxSeconds();
        response.plannedRirMin = sessionExercise.getPlannedRirMin();
        response.plannedRirMax = sessionExercise.getPlannedRirMax();
        response.plannedDistanceMeters = sessionExercise.getPlannedDistanceMeters();
        response.plannedRestSeconds = sessionExercise.getPlannedRestSeconds();
        response.plannedExecutionInstructions=sessionExercise.getPlannedExecutionInstructions();
        response.plannedRequirementNotes=sessionExercise.getPlannedRequirementNotes();
        return response;
    }

    public Integer getPlannedExerciseOrder() { return plannedExerciseOrder; }
    public Integer getPlannedSets() { return plannedSets; }
    public BigDecimal getPlannedDistanceMeters() { return plannedDistanceMeters; }
    public Integer getPlannedRestSeconds() { return plannedRestSeconds; }
    public Integer getPlannedReps() { return plannedReps; }
    public Integer getPlannedRepsMax() { return plannedRepsMax; }
    public Integer getPlannedDurationSeconds() { return plannedDurationSeconds; }
    public Integer getPlannedDurationMaxSeconds() { return plannedDurationMaxSeconds; }
    public Integer getPlannedRirMin() { return plannedRirMin; }
    public Integer getPlannedRirMax() { return plannedRirMax; }

    public Long getId() {
        return id;
    }

    public Long getWorkoutExerciseId() {
        return workoutExerciseId;
    }

    public String getExerciseVariantCode() { return exerciseVariantCode; }
    public boolean isExtra() { return extra; }

    public boolean isCompleted() {
        return completed;
    }

    public Integer getRestSeconds() {
        return restSeconds;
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
}
