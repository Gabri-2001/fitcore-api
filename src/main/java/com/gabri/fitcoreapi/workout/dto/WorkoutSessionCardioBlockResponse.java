package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.CardioPrescription;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCardioBlock;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;

public record WorkoutSessionCardioBlockResponse(
        Long id, Long sourceCardioBlockId, int blockOrder,
        CardioPrescription.Modality modality, CardioPrescription.Phase phase,
        CardioPrescription.Intensity intensity, int durationMinSeconds, int durationMaxSeconds,
        BigDecimal targetDistanceMeters, String instructions, WorkoutSessionCardioBlock.Status status,
        Instant actualStartedAt, Integer actualElapsedSeconds, Integer actualMovingSeconds,
        BigDecimal actualDistanceMeters, Integer averageHeartRate, CardioPrescription.Intensity perceivedIntensity,
        String notes, BigDecimal averageSpeedKmh, BigDecimal averagePaceSecondsPerKm, String metricTimeBasis
) {
    public static WorkoutSessionCardioBlockResponse from(WorkoutSessionCardioBlock block) {
        var p = block.getPrescription();
        var distance = block.getActualDistanceMeters();
        var moving = block.getActualMovingSeconds();
        var elapsed = block.getActualElapsedSeconds();
        var seconds = moving != null ? moving : elapsed;
        BigDecimal speed = null, pace = null;
        String basis = null;
        if (distance != null && seconds != null && seconds > 0) {
            basis = moving != null ? "MOVING" : "ELAPSED";
            speed = distance.multiply(new BigDecimal("3.6"))
                    .divide(BigDecimal.valueOf(seconds), 2, RoundingMode.HALF_UP);
            if (distance.signum() > 0)
                pace = BigDecimal.valueOf(seconds).multiply(BigDecimal.valueOf(1000))
                        .divide(distance, 0, RoundingMode.HALF_UP);
        }
        return new WorkoutSessionCardioBlockResponse(block.getId(), block.getSourceCardioBlockId(),
                block.getBlockOrder(), p.getModality(), p.getPhase(), p.getIntensity(),
                p.getDurationMinSeconds(), p.getDurationMaxSeconds(), p.getTargetDistanceMeters(),
                block.getInstructions(), block.getStatus(), block.getActualStartedAt(), elapsed, moving,
                distance, block.getAverageHeartRate(), block.getPerceivedIntensity(), block.getNotes(),
                speed, pace, basis);
    }
}
