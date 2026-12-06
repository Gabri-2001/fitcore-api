package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Session-owned cardiovascular prescription snapshot and measured result.
 * Pending and skipped blocks never represent performed endurance activities.
 * No endurance write or REST exposure is introduced by this foundation.
 */
@Entity
@Table(name = "workout_session_cardio_blocks", uniqueConstraints =
        @UniqueConstraint(columnNames = {"workout_session_id", "block_order"}))
public class WorkoutSessionCardioBlock extends BaseEntity {
    public enum Status { PENDING, COMPLETED, SKIPPED }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_session_id", nullable = false)
    private WorkoutSession workoutSession;

    // Provenance only: no FK to a mutable or removable plan block.
    @Column(name = "source_cardio_block_id")
    private Long sourceCardioBlockId;

    @Column(name = "block_order", nullable = false)
    private int blockOrder;
    @Embedded
    private CardioPrescription prescription;
    @Column(length = 1000)
    private String instructions;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.PENDING;
    @Column(name = "actual_started_at")
    private Instant actualStartedAt;
    @Column(name = "actual_elapsed_seconds")
    private Integer actualElapsedSeconds;
    @Column(name = "actual_moving_seconds")
    private Integer actualMovingSeconds;
    @Column(name = "actual_distance_meters", precision = 12, scale = 2)
    private BigDecimal actualDistanceMeters;
    @Column(name = "average_heart_rate")
    private Integer averageHeartRate;
    @Enumerated(EnumType.STRING)
    @Column(name = "perceived_intensity", length = 24)
    private CardioPrescription.Intensity perceivedIntensity;
    @Column(length = 1500)
    private String notes;

    protected WorkoutSessionCardioBlock() {}

    static WorkoutSessionCardioBlock snapshot(WorkoutSession session, WorkoutDayCardioBlock planned) {
        Objects.requireNonNull(session).requireInProgress();
        Objects.requireNonNull(planned);
        var p = planned.getPrescription();
        var block = new WorkoutSessionCardioBlock();
        block.workoutSession = session;
        block.sourceCardioBlockId = planned.getId();
        block.blockOrder = planned.getBlockOrder();
        block.prescription = new CardioPrescription(p.getModality(), p.getPhase(), p.getIntensity(),
                p.getDurationMinSeconds(), p.getDurationMaxSeconds(), p.getTargetDistanceMeters());
        block.instructions = planned.getInstructions();
        return block;
    }

    /**
     * Replace the measured result of this same block, never append an activity.
     * Moving time, distance, start time and heart rate remain unknown unless supplied.
     */
    public void recordResult(Instant startedAt, int elapsedSeconds, Integer movingSeconds,
            BigDecimal distanceMeters, Integer heartRate, CardioPrescription.Intensity perceivedIntensity,
            String notes) {
        workoutSession.requireInProgress();
        if (elapsedSeconds < 1 || (movingSeconds != null && (movingSeconds < 1 || movingSeconds > elapsedSeconds)))
            throw new IllegalArgumentException("Invalid actual cardio duration");
        if (distanceMeters != null && (distanceMeters.signum() < 0 ||
                distanceMeters.stripTrailingZeros().scale() > 2 ||
                distanceMeters.compareTo(new BigDecimal("9999999999.99")) > 0))
            throw new IllegalArgumentException("Invalid actual cardio distance");
        if (heartRate != null && (heartRate < 20 || heartRate > 260))
            throw new IllegalArgumentException("Invalid average heart rate");
        String validatedNotes = WorkoutDayTemplate.optionalText(notes, 1500);
        this.actualStartedAt = startedAt;
        this.actualElapsedSeconds = elapsedSeconds;
        this.actualMovingSeconds = movingSeconds;
        this.actualDistanceMeters = distanceMeters;
        this.averageHeartRate = heartRate;
        this.perceivedIntensity = perceivedIntensity;
        this.notes = validatedNotes;
        this.status = Status.COMPLETED;
    }

    /** Explicit omission of an unperformed block; do not silently erase measured results. */
    public void skip() {
        workoutSession.requireInProgress();
        if (status == Status.COMPLETED)
            throw new IllegalStateException("Cannot skip a cardio block with a measured result");
        status = Status.SKIPPED;
    }

    public WorkoutSession getWorkoutSession() { return workoutSession; }
    public Long getSourceCardioBlockId() { return sourceCardioBlockId; }
    public int getBlockOrder() { return blockOrder; }
    public CardioPrescription getPrescription() { return prescription; }
    public String getInstructions() { return instructions; }
    public Status getStatus() { return status; }
    public Instant getActualStartedAt() { return actualStartedAt; }
    public Integer getActualElapsedSeconds() { return actualElapsedSeconds; }
    public Integer getActualMovingSeconds() { return actualMovingSeconds; }
    public BigDecimal getActualDistanceMeters() { return actualDistanceMeters; }
    public Integer getAverageHeartRate() { return averageHeartRate; }
    public CardioPrescription.Intensity getPerceivedIntensity() { return perceivedIntensity; }
    public String getNotes() { return notes; }
}
