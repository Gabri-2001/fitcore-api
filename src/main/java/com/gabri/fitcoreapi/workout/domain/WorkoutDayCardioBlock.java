package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.util.Objects;

/** Saved planned cardio; does not represent a performed endurance activity. */
@Entity
@Table(name = "workout_day_cardio_blocks", uniqueConstraints =
        @UniqueConstraint(columnNames = {"workout_day_id", "block_order"}))
public class WorkoutDayCardioBlock extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_day_id", nullable = false)
    private WorkoutDay workoutDay;
    @Column(name = "block_order", nullable = false)
    private int blockOrder;
    @Embedded
    private CardioPrescription prescription;
    @Column(length = 1000)
    private String instructions;

    protected WorkoutDayCardioBlock() {}

    public WorkoutDayCardioBlock(int blockOrder, CardioPrescription prescription, String instructions) {
        if (blockOrder < 1) throw new IllegalArgumentException("La posición debe ser positiva");
        this.blockOrder = blockOrder;
        this.prescription = Objects.requireNonNull(prescription);
        this.instructions = WorkoutDayTemplate.optionalText(instructions, 1000);
    }

    void setWorkoutDay(WorkoutDay day) { this.workoutDay = day; }
    public int getBlockOrder() { return blockOrder; }
    public CardioPrescription getPrescription() { return prescription; }
    public String getInstructions() { return instructions; }

    public WorkoutDayCardioBlock copyPrescription() {
        var p = prescription;
        return new WorkoutDayCardioBlock(blockOrder, new CardioPrescription(p.getModality(), p.getPhase(),
                p.getIntensity(), p.getDurationMinSeconds(), p.getDurationMaxSeconds(), p.getTargetDistanceMeters()), instructions);
    }
}
