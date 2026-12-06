package com.gabri.fitcoreapi.progress.dto;

import java.math.BigDecimal;

public record TrainingPeriodStatsResponse(
        long workouts,
        long durationMinutes,
        long completedSets,
        BigDecimal totalVolume,
        BigDecimal bestEstimatedOneRepMax,
        CircuitPeriodStats circuits
) {
    public TrainingPeriodStatsResponse(long workouts,long durationMinutes,long completedSets,
            BigDecimal totalVolume,BigDecimal bestEstimatedOneRepMax) {
        this(workouts,durationMinutes,completedSets,totalVolume,bestEstimatedOneRepMax,CircuitPeriodStats.empty());
    }
}
