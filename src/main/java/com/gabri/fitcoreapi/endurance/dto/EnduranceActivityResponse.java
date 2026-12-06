package com.gabri.fitcoreapi.endurance.dto;

import com.gabri.fitcoreapi.endurance.domain.EnduranceActivity;
import com.gabri.fitcoreapi.endurance.domain.EnduranceLap;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;

public record EnduranceActivityResponse(
    Long id,String activityType,String source,Instant startedAt,
    int elapsedSeconds,Integer movingSeconds,BigDecimal distanceMeters,
    Integer averagePaceSecondsPerKm,BigDecimal averageSpeedKmh,
    BigDecimal elevationGainMeters,Integer averageHeartRate,Integer averageCadence,
    Integer averagePowerWatts,String notes,List<Lap> laps,String metricTimeBasis
) {
    public record Lap(int lapNumber,BigDecimal distanceMeters,int durationSeconds,
        Integer averageHeartRate) {
        public static Lap from(EnduranceLap lap) {
            return new Lap(lap.getLapNumber(),lap.getDistanceMeters(),
                lap.getDurationSeconds(),lap.getAverageHeartRate());
        }
    }
    public static EnduranceActivityResponse from(EnduranceActivity a) {
        BigDecimal distance=a.getDistanceMeters();
        var metrics=EnduranceMetrics.from(distance,a.getElapsedSeconds(),a.getMovingSeconds());
        Integer pace=metrics.paceSecondsPerKm()!=null &&
                metrics.paceSecondsPerKm().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE))<=0
                ? metrics.paceSecondsPerKm().intValueExact():null;
        BigDecimal speed=metrics.speedKmh();
        return new EnduranceActivityResponse(a.getId(),a.getActivityType(),a.getSource(),
            a.getStartedAt(),a.getElapsedSeconds(),a.getMovingSeconds(),
            distance,pace,speed,a.getElevationGainMeters(),a.getAverageHeartRate(),
            a.getAverageCadence(),a.getAveragePowerWatts(),a.getNotes(),
            a.getLaps().stream().map(Lap::from).toList(),metrics.timeBasis());
    }
}
