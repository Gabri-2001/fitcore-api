package com.gabri.fitcoreapi.workout.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public class CreateWorkoutExerciseRequest {
    @NotBlank
    private String exerciseVariantCode;
    @NotNull @Min(1)
    private Integer sets;
    @Min(1)
    private Integer reps;
    @Min(1)
    private Integer targetDurationSeconds;
    @jakarta.validation.constraints.DecimalMin("0.01")
    private java.math.BigDecimal targetDistanceMeters;
    @Min(1)
    private Integer repsMax;
    @Min(1)
    private Integer targetDurationMaxSeconds;
    @Min(0) @jakarta.validation.constraints.Max(10)
    private Integer targetRirMin;
    @Min(0) @jakarta.validation.constraints.Max(10)
    private Integer targetRirMax;
    private com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode countingMode;
    public com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode getCountingMode() { return countingMode; }
    @Min(0)
    private Integer restSeconds;
    @NotNull @Min(1)
    private Integer exerciseOrder;

    @jakarta.validation.constraints.Size(max=1000)
    private String executionInstructions;
    @jakarta.validation.constraints.Size(max=500)
    private String requirementNotes;
    public String getExecutionInstructions(){return executionInstructions;}
    public String getRequirementNotes(){return requirementNotes;}

    public CreateWorkoutExerciseRequest() {
    }

    public String getExerciseVariantCode() { return exerciseVariantCode; }
    public Integer getSets() { return sets; }
    public Integer getReps() { return reps; }
    public Integer getTargetDurationSeconds() { return targetDurationSeconds; }
    public java.math.BigDecimal getTargetDistanceMeters() { return targetDistanceMeters; }
    public Integer getRepsMax() { return repsMax; }
    public Integer getTargetDurationMaxSeconds() { return targetDurationMaxSeconds; }
    public Integer getTargetRirMin() { return targetRirMin; }
    public Integer getTargetRirMax() { return targetRirMax; }
    public Integer getRestSeconds() { return restSeconds; }
    public Integer getExerciseOrder() { return exerciseOrder; }
}
