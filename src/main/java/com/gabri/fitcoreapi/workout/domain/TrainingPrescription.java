package com.gabri.fitcoreapi.workout.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;

/** Planned targets only. Never represents actual repetitions, load or effort. */
@Embeddable
public class TrainingPrescription {
    public enum Unit { REPETITIONS, SECONDS }
    public enum CountingMode { TOTAL, PER_SIDE }

    @Column(nullable = false)
    private int sets;
    @Enumerated(EnumType.STRING)
    @Column(name = "target_unit", nullable = false, length = 24)
    private Unit unit;
    @Column(name = "target_min", nullable = false)
    private int targetMin;
    @Column(name = "target_max", nullable = false)
    private int targetMax;
    @Enumerated(EnumType.STRING)
    @Column(name = "counting_mode", nullable = false, length = 24)
    private CountingMode countingMode;
    @Column(name = "target_rir_min")
    private Integer targetRirMin;
    @Column(name = "target_rir_max")
    private Integer targetRirMax;
    @Column(name = "rest_seconds", nullable = false)
    private int restSeconds;

    protected TrainingPrescription() {}

    public TrainingPrescription(int sets, Unit unit, int targetMin, int targetMax,
            CountingMode countingMode, Integer targetRirMin, Integer targetRirMax, int restSeconds) {
        this.unit = Objects.requireNonNull(unit, "unit");
        this.countingMode = Objects.requireNonNull(countingMode, "countingMode");
        if (sets < 1 || targetMin < 1 || targetMax < targetMin || restSeconds < 0)
            throw new IllegalArgumentException("Invalid planned series, range or rest");
        if ((targetRirMin == null) != (targetRirMax == null) ||
            (targetRirMin != null && (unit != Unit.REPETITIONS ||
                targetRirMin < 0 || targetRirMax > 10 || targetRirMax < targetRirMin)))
            throw new IllegalArgumentException("Invalid planned RIR range");
        this.sets = sets;
        this.targetMin = targetMin;
        this.targetMax = targetMax;
        this.targetRirMin = targetRirMin;
        this.targetRirMax = targetRirMax;
        this.restSeconds = restSeconds;
    }

    public int getSets() { return sets; }
    public Unit getUnit() { return unit; }
    public int getTargetMin() { return targetMin; }
    public int getTargetMax() { return targetMax; }
    public CountingMode getCountingMode() { return countingMode; }
    public Integer getTargetRirMin() { return targetRirMin; }
    public Integer getTargetRirMax() { return targetRirMax; }
    public int getRestSeconds() { return restSeconds; }
}
