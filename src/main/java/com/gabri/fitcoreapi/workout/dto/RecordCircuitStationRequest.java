package com.gabri.fitcoreapi.workout.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record RecordCircuitStationRequest(
        @DecimalMin("0") @Digits(integer=6,fraction=2) BigDecimal weight,
        @Min(0) Integer reps,
        @Min(0) @Max(10) Integer rir,
        @DecimalMin("0") @DecimalMax("10") @Digits(integer=2,fraction=1) BigDecimal rpe,
        @Size(max=500) String notes,
        @Min(1) Integer durationSeconds,
        @DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal distanceMeters,
        @DecimalMin("0") @Digits(integer=6,fraction=2) BigDecimal addedWeightKg,
        @DecimalMin("0") @Digits(integer=6,fraction=2) BigDecimal assistanceWeightKg,
        @Pattern(regexp="EXTERNAL_LOAD|BODYWEIGHT|WEIGHTED|ASSISTED") String loadMode) {}
