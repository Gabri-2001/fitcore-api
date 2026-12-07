package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.CardioPrescription;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public record RecordSessionCardioRequest(
        Instant actualStartedAt,
        @NotNull @Min(1) Integer actualElapsedSeconds,
        @Min(1) Integer actualMovingSeconds,
        @DecimalMin("0") @Digits(integer=10, fraction=2) BigDecimal actualDistanceMeters,
        @Min(20) @Max(260) Integer averageHeartRate,
        CardioPrescription.Intensity perceivedIntensity,
        @Size(max=1500) String notes
) {}
