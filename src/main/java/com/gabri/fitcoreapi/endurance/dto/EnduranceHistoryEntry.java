package com.gabri.fitcoreapi.endurance.dto;

import com.gabri.fitcoreapi.endurance.domain.EnduranceActivity;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCardioBlock;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

/** Read-only union of two independent sources. Source-qualified key avoids ID collisions. */
public record EnduranceHistoryEntry(String key, Long id, String activityType, String modality, String source,
        Long workoutSessionId, LocalDate sessionDate, Instant startedAt,
        Integer elapsedSeconds, Integer movingSeconds, BigDecimal distanceMeters,
        BigDecimal averagePaceSecondsPerKm, BigDecimal averageSpeedKmh, String metricTimeBasis,
        Integer averageHeartRate, String perceivedIntensity, String notes) {

    public LocalDate sortDate() {
        return sessionDate!=null?sessionDate:startedAt.atZone(ZoneOffset.UTC).toLocalDate();
    }
    public static EnduranceHistoryEntry fromManual(EnduranceActivity a) {
        var m=EnduranceMetrics.from(a.getDistanceMeters(),a.getElapsedSeconds(),a.getMovingSeconds());
        return new EnduranceHistoryEntry("activity:"+a.getId(),a.getId(),a.getActivityType(),null,a.getSource(),
                null,null,a.getStartedAt(),a.getElapsedSeconds(),a.getMovingSeconds(),a.getDistanceMeters(),
                m.paceSecondsPerKm(),m.speedKmh(),m.timeBasis(),a.getAverageHeartRate(),null,a.getNotes());
    }
    public static EnduranceHistoryEntry fromSession(WorkoutSessionCardioBlock b) {
        var s=b.getWorkoutSession();
        var m=EnduranceMetrics.from(b.getActualDistanceMeters(),b.getActualElapsedSeconds(),b.getActualMovingSeconds());
        return new EnduranceHistoryEntry("session-cardio:"+b.getId(),b.getId(),b.getPrescription().getModality().getActivityType(),
                b.getPrescription().getModality().name(),"WORKOUT_SESSION",s.getId(),s.getSessionDate(),b.getActualStartedAt(),
                b.getActualElapsedSeconds(),b.getActualMovingSeconds(),b.getActualDistanceMeters(),
                m.paceSecondsPerKm(),m.speedKmh(),m.timeBasis(),b.getAverageHeartRate(),
                b.getPerceivedIntensity()==null?null:b.getPerceivedIntensity().name(),b.getNotes());
    }
}
