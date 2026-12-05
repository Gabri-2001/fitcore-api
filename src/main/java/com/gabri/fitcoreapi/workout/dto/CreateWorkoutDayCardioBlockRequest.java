package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.CardioPrescription;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record CreateWorkoutDayCardioBlockRequest(
        @NotNull @Min(1) Integer blockOrder,
        @NotNull CardioPrescription.Modality modality,
        @NotNull CardioPrescription.Phase phase,
        @NotNull CardioPrescription.Intensity intensity,
        @NotNull @Min(1) Integer durationMinSeconds,
        @NotNull @Min(1) Integer durationMaxSeconds,
        @DecimalMin("0.01") @Digits(integer=10, fraction=2) BigDecimal targetDistanceMeters,
        @Size(max=1000) String instructions
) {
    public WorkoutDayCardioBlock toDomain() {
        if (blockOrder == null || modality == null || phase == null || intensity == null ||
                durationMinSeconds == null || durationMaxSeconds == null)
            throw new IllegalArgumentException("Faltan datos del bloque cardiovascular");
        return new WorkoutDayCardioBlock(blockOrder,
                new CardioPrescription(modality, phase, intensity, durationMinSeconds, durationMaxSeconds,
                        targetDistanceMeters), instructions);
    }
}
