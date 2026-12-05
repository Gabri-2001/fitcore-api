package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** A versioned definition, not an assigned workout. No publication or import yet. */
@Entity
@Table(name = "workout_day_templates", uniqueConstraints =
        @UniqueConstraint(columnNames = {"code", "template_version"}))
public class WorkoutDayTemplate extends BaseEntity {
    public enum ExperienceLevel { BEGINNER, INTERMEDIATE, ADVANCED }

    @Column(nullable = false, length = 120)
    private String code;
    @Column(name = "template_version", nullable = false)
    private int version;
    @Column(nullable = false, length = 120)
    private String name;
    @Enumerated(EnumType.STRING)
    @Column(name = "day_type", nullable = false, length = 40)
    private WorkoutDayType dayType;
    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", nullable = false, length = 24)
    private ExperienceLevel experienceLevel;
    @Column(length = 1500)
    private String description;
    @Column(name = "source_reference", nullable = false, length = 500)
    private String sourceReference;

    @OneToMany(mappedBy = "template", cascade = CascadeType.PERSIST)
    @OrderBy("exerciseOrder ASC, optionOrder ASC")
    private List<WorkoutTemplateExercise> exercises = new ArrayList<>();

    @OneToMany(mappedBy = "template", cascade = CascadeType.PERSIST)
    @OrderBy("blockOrder ASC")
    private List<WorkoutTemplateCardioBlock> cardioBlocks = new ArrayList<>();

    /** One ordered step: either one exercise slot with alternatives, or one cardio block. */
    public record OrderedStep(int order, List<WorkoutTemplateExercise> options,
                              WorkoutTemplateCardioBlock cardioBlock) {
        public boolean isCardio() { return cardioBlock != null; }
    }

    protected WorkoutDayTemplate() {}

    public WorkoutDayTemplate(String code, int version, String name, WorkoutDayType dayType,
            ExperienceLevel experienceLevel, String description, String sourceReference) {
        if (version < 1) throw new IllegalArgumentException("Template version must be positive");
        this.code = requireText(code, 120);
        this.version = version;
        this.name = requireText(name, 120);
        this.dayType = Objects.requireNonNull(dayType);
        this.experienceLevel = Objects.requireNonNull(experienceLevel);
        this.description = optionalText(description, 1500);
        this.sourceReference = requireText(sourceReference, 500);
    }

    public void addOption(int exerciseOrder, int optionOrder, ExerciseVariant variant,
            TrainingPrescription prescription, String rationale, String requirementNotes) {
        if (getId() != null) throw new IllegalStateException("Create a new template version to change a stored definition");
        if (dayType == WorkoutDayType.REST)
            throw new IllegalArgumentException("Rest templates must remain empty");
        if (exerciseOrder < 1 || optionOrder < 1)
            throw new IllegalArgumentException("Orders must be positive");
        Objects.requireNonNull(variant);
        var slot = exercises.stream().filter(e -> e.getExerciseOrder() == exerciseOrder).toList();
        if (slot.stream().anyMatch(e -> e.getVariant().getCode().equals(variant.getCode())))
            throw new IllegalArgumentException("Duplicate variant in exercise slot");
        if (cardioBlocks.stream().anyMatch(b -> b.getBlockOrder() == exerciseOrder))
            throw new IllegalArgumentException("Exercise slot conflicts with a cardio block");
        if (slot.isEmpty() && exerciseOrder != lastStepOrder() + 1)
            throw new IllegalArgumentException("Template steps must be contiguous");
        if (optionOrder != slot.size() + 1)
            throw new IllegalArgumentException("Primary option must precede alternatives");
        exercises.add(new WorkoutTemplateExercise(this, exerciseOrder, optionOrder, variant,
                prescription, rationale, requirementNotes));
    }

    public void addCardioBlock(int order, CardioPrescription prescription, String instructions) {
        if (getId() != null) throw new IllegalStateException("Create a new template version to change a stored definition");
        if (dayType == WorkoutDayType.REST)
            throw new IllegalArgumentException("Rest templates must remain empty");
        if (order < 1 || order != lastStepOrder() + 1)
            throw new IllegalArgumentException("Template steps must be contiguous");
        cardioBlocks.add(new WorkoutTemplateCardioBlock(this, order, prescription, instructions));
    }

    private int lastStepOrder() {
        return Math.max(exercises.stream().mapToInt(WorkoutTemplateExercise::getExerciseOrder).max().orElse(0),
                cardioBlocks.stream().mapToInt(WorkoutTemplateCardioBlock::getBlockOrder).max().orElse(0));
    }

    public List<WorkoutTemplateCardioBlock> getCardioBlocks() {
        return cardioBlocks.stream().sorted(java.util.Comparator
                .comparingInt(WorkoutTemplateCardioBlock::getBlockOrder)).toList();
    }

    public List<OrderedStep> getOrderedSteps() {
        var steps = new ArrayList<OrderedStep>();
        for (var primary : getPrimaryExercises()) {
            int order = primary.getExerciseOrder();
            steps.add(new OrderedStep(order,
                    getExercises().stream().filter(e -> e.getExerciseOrder() == order).toList(), null));
        }
        for (var block : getCardioBlocks()) {
            steps.add(new OrderedStep(block.getBlockOrder(), List.of(), block));
        }
        return steps.stream().sorted(java.util.Comparator.comparingInt(OrderedStep::order)).toList();
    }

    static String requireText(String value, int limit) {
        if (value == null || value.isBlank() || value.length() > limit)
            throw new IllegalArgumentException("Missing or invalid template text");
        return value;
    }
    static String optionalText(String value, int limit) {
        if (value != null && value.length() > limit)
            throw new IllegalArgumentException("Template text too long");
        return value;
    }

    public String getCode() { return code; }
    public int getVersion() { return version; }
    public String getName() { return name; }
    public WorkoutDayType getDayType() { return dayType; }
    public ExperienceLevel getExperienceLevel() { return experienceLevel; }
    public String getDescription() { return description; }
    public String getSourceReference() { return sourceReference; }
    public List<WorkoutTemplateExercise> getExercises() {
        return exercises.stream().sorted(java.util.Comparator
                .comparingInt(WorkoutTemplateExercise::getExerciseOrder)
                .thenComparingInt(WorkoutTemplateExercise::getOptionOrder)).toList();
    }
    public List<WorkoutTemplateExercise> getPrimaryExercises() {
        return getExercises().stream().filter(WorkoutTemplateExercise::isPrimary).toList();
    }
}
