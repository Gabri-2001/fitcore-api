package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.CardioPrescription;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock;
import java.math.BigDecimal;

public record WorkoutDayCardioBlockResponse(
        Long id, int blockOrder, CardioPrescription.Modality modality,
        CardioPrescription.Phase phase, CardioPrescription.Intensity intensity,
        int durationMinSeconds, int durationMaxSeconds, BigDecimal targetDistanceMeters,
        String instructions
) {
    public static WorkoutDayCardioBlockResponse from(WorkoutDayCardioBlock block) {
        var p = block.getPrescription();
        return new WorkoutDayCardioBlockResponse(block.getId(), block.getBlockOrder(),
                p.getModality(), p.getPhase(), p.getIntensity(), p.getDurationMinSeconds(),
                p.getDurationMaxSeconds(), p.getTargetDistanceMeters(), block.getInstructions());
    }
}
