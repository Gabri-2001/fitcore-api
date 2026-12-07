package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import com.gabri.fitcoreapi.exercise.domain.Laterality;
import jakarta.persistence.*;
import java.util.Objects;

/** Option 1 is the principal exercise; options 2+ replace it, never add extra volume. */
@Entity
@Table(name = "workout_template_exercises", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"template_id", "exercise_order", "option_order"}),
        @UniqueConstraint(columnNames = {"template_id", "exercise_order", "exercise_variant_id"})
})
public class WorkoutTemplateExercise extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    private WorkoutDayTemplate template;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exercise_variant_id", nullable = false)
    private ExerciseVariant variant;
    @Column(name = "exercise_order", nullable = false)
    private int exerciseOrder;
    @Column(name = "option_order", nullable = false)
    private int optionOrder;
    @Embedded
    private TrainingPrescription prescription;
    @Column(length = 1000)
    private String rationale;
    @Column(name = "requirement_notes", length = 500)
    private String requirementNotes;

    protected WorkoutTemplateExercise() {}

    WorkoutTemplateExercise(WorkoutDayTemplate template, int exerciseOrder, int optionOrder,
            ExerciseVariant variant, TrainingPrescription prescription, String rationale, String requirementNotes) {
        this.template = Objects.requireNonNull(template);
        this.variant = Objects.requireNonNull(variant);
        this.prescription = Objects.requireNonNull(prescription);
        if (!variant.isActive() || variant.getExercise() == null || !variant.getExercise().isActive())
            throw new IllegalArgumentException("Template requires an active catalogue variant and exercise");
        if (!prescription.getUnit().name().equals(variant.getExercise().getDefaultUnit()))
            throw new IllegalArgumentException("Prescription unit does not match catalogue");
        if (template.getExperienceLevel() == WorkoutDayTemplate.ExperienceLevel.BEGINNER && variant.isRequiresCaution())
            throw new IllegalArgumentException("Caution variants require a separate reviewed progression");
        if (prescription.getCountingMode() == TrainingPrescription.CountingMode.PER_SIDE &&
                variant.getLaterality() != Laterality.UNILATERAL &&
                variant.getLaterality() != Laterality.ALTERNATING &&
                variant.getLaterality() != Laterality.ISO_LATERAL)
            throw new IllegalArgumentException("Per-side targets require compatible laterality");
        this.exerciseOrder = exerciseOrder;
        this.optionOrder = optionOrder;
        this.rationale = WorkoutDayTemplate.optionalText(rationale, 1000);
        this.requirementNotes = WorkoutDayTemplate.optionalText(requirementNotes, 500);
    }

    public ExerciseVariant getVariant() { return variant; }
    public int getExerciseOrder() { return exerciseOrder; }
    public int getOptionOrder() { return optionOrder; }
    public boolean isPrimary() { return optionOrder == 1; }
    public TrainingPrescription getPrescription() { return prescription; }
    public String getRationale() { return rationale; }
    public String getRequirementNotes() { return requirementNotes; }
}
