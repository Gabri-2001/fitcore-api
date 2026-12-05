package com.gabri.fitcoreapi.workout.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.Objects;

/** Planned cardiovascular work, independent of actual distance, heart rate and elapsed time. */
@Embeddable
public class CardioPrescription {
    public enum Modality {
        WALK("WALK"), RUN("RUN"), TRAIL_RUN("TRAIL_RUN"),
        TREADMILL_WALK("TREADMILL"), TREADMILL_RUN("TREADMILL"),
        BIKE("BIKE"), STATIONARY_BIKE("BIKE");

        private final String activityType;
        Modality(String activityType) { this.activityType = activityType; }
        public String getActivityType() { return activityType; }
    }

    public enum Phase { WARM_UP, MAIN, COOL_DOWN }
    public enum Intensity { EASY, MODERATE, VIGOROUS }

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Modality modality;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Phase phase;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Intensity intensity;
    @Column(name = "duration_min_seconds", nullable = false)
    private int durationMinSeconds;
    @Column(name = "duration_max_seconds", nullable = false)
    private int durationMaxSeconds;
    @Column(name = "target_distance_meters", precision = 12, scale = 2)
    private BigDecimal targetDistanceMeters;

    protected CardioPrescription() {}

    public CardioPrescription(Modality modality, Phase phase, Intensity intensity,
            int durationMinSeconds, int durationMaxSeconds, BigDecimal targetDistanceMeters) {
        this.modality = Objects.requireNonNull(modality, "modality");
        this.phase = Objects.requireNonNull(phase, "phase");
        this.intensity = Objects.requireNonNull(intensity, "intensity");
        if (durationMinSeconds < 1 || durationMaxSeconds < durationMinSeconds)
            throw new IllegalArgumentException("Invalid planned cardio duration");
        if (targetDistanceMeters != null && (targetDistanceMeters.signum() <= 0 ||
                targetDistanceMeters.stripTrailingZeros().scale() > 2 ||
                targetDistanceMeters.compareTo(new BigDecimal("9999999999.99")) > 0))
            throw new IllegalArgumentException("Invalid planned cardio distance");
        this.durationMinSeconds = durationMinSeconds;
        this.durationMaxSeconds = durationMaxSeconds;
        this.targetDistanceMeters = targetDistanceMeters;
    }

    public Modality getModality() { return modality; }
    public Phase getPhase() { return phase; }
    public Intensity getIntensity() { return intensity; }
    public int getDurationMinSeconds() { return durationMinSeconds; }
    public int getDurationMaxSeconds() { return durationMaxSeconds; }
    public BigDecimal getTargetDistanceMeters() { return targetDistanceMeters; }
}
