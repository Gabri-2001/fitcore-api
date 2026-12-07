package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.util.Objects;

/** One continuous planned cardio block; never creates an executed endurance record. */
@Entity
@Table(name = "workout_template_cardio_blocks", uniqueConstraints =
        @UniqueConstraint(columnNames = {"template_id", "block_order"}))
public class WorkoutTemplateCardioBlock extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    private WorkoutDayTemplate template;
    @Column(name = "block_order", nullable = false)
    private int blockOrder;
    @Embedded
    private CardioPrescription prescription;
    @Column(length = 1000)
    private String instructions;

    protected WorkoutTemplateCardioBlock() {}

    WorkoutTemplateCardioBlock(WorkoutDayTemplate template, int blockOrder,
            CardioPrescription prescription, String instructions) {
        this.template = Objects.requireNonNull(template);
        if (blockOrder < 1) throw new IllegalArgumentException("Block order must be positive");
        this.blockOrder = blockOrder;
        this.prescription = Objects.requireNonNull(prescription);
        if (template.getExperienceLevel() == WorkoutDayTemplate.ExperienceLevel.BEGINNER &&
                prescription.getIntensity() == CardioPrescription.Intensity.VIGOROUS)
            throw new IllegalArgumentException("Beginner templates use easy or moderate cardio");
        this.instructions = WorkoutDayTemplate.optionalText(instructions, 1000);
    }

    public int getBlockOrder() { return blockOrder; }
    public CardioPrescription getPrescription() { return prescription; }
    public String getInstructions() { return instructions; }
}
