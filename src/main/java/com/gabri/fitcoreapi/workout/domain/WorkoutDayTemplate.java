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

    @OneToMany(mappedBy = "template", cascade = CascadeType.PERSIST)
    @OrderBy("firstExerciseOrder ASC")
    private List<WorkoutTemplateCircuit> circuits = new ArrayList<>();

    /** A sequential step or a group of circuit stations, executed in rounds. */
    public record ExecutionBlock(int order, List<OrderedStep> steps, WorkoutTemplateCircuit circuit) {
        public boolean isCircuit() { return circuit != null; }
    }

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
        if (circuits.stream().anyMatch(c -> c.contains(exerciseOrder)))
            requireCircuitStationPrescription(prescription);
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

    /**
     * Group already defined exercise slots. Every option must be one set per round
     * with zero individual rest; the circuit owns transition and round recovery.
     */
    public void addCircuit(String name, int firstOrder, int lastOrder, int rounds,
            int transitionRestSeconds, int roundRestSeconds, String instructions) {
        if (getId() != null) throw new IllegalStateException("Create a new template version to change a stored definition");
        if (dayType == WorkoutDayType.REST)
            throw new IllegalArgumentException("Rest templates must remain empty");
        var circuit = new WorkoutTemplateCircuit(this, name, firstOrder, lastOrder,
                rounds, transitionRestSeconds, roundRestSeconds, instructions);
        if (lastOrder > lastStepOrder())
            throw new IllegalArgumentException("Define circuit stations before grouping them");
        if (circuits.stream().anyMatch(c -> firstOrder <= c.getLastExerciseOrder()
                && lastOrder >= c.getFirstExerciseOrder()))
            throw new IllegalArgumentException("Circuits cannot overlap or nest");
        var stations = getOrderedSteps().stream().filter(s -> circuit.contains(s.order())).toList();
        if (stations.size() != (long) lastOrder - firstOrder + 1 || stations.stream().anyMatch(OrderedStep::isCardio))
            throw new IllegalArgumentException("Circuit requires contiguous exercise slots without cardio blocks");
        for (var station : stations)
            for (var option : station.options()) requireCircuitStationPrescription(option.getPrescription());
        circuits.add(circuit);
    }

    private static void requireCircuitStationPrescription(TrainingPrescription prescription) {
        Objects.requireNonNull(prescription);
        if (prescription.getSets() != 1 || prescription.getRestSeconds() != 0)
            throw new IllegalArgumentException("Circuit station options require one set per round and circuit-owned rest");
    }

    public List<WorkoutTemplateCircuit> getCircuits() {
        return circuits.stream().sorted(java.util.Comparator
                .comparingInt(WorkoutTemplateCircuit::getFirstExerciseOrder)).toList();
    }

    /** Canonical execution order; do not execute the flat catalogue slots independently. */
    public List<ExecutionBlock> getExecutionBlocks() {
        var steps = getOrderedSteps();
        var blocks = new ArrayList<ExecutionBlock>();
        for (var step : steps) {
            var circuit = getCircuits().stream().filter(c -> c.contains(step.order())).findFirst().orElse(null);
            if (circuit == null) blocks.add(new ExecutionBlock(step.order(), List.of(step), null));
            else if (step.order() == circuit.getFirstExerciseOrder())
                blocks.add(new ExecutionBlock(step.order(),
                        steps.stream().filter(s -> circuit.contains(s.order())).toList(), circuit));
        }
        return List.copyOf(blocks);
    }

    /** Exercise-set count for primary options; includes mobility, excludes continuous cardio. */
    public long getPlannedPrimarySets() {
        long sets = 0;
        for (var block : getExecutionBlocks()) {
            if (block.isCircuit()) sets += block.circuit().getPlannedStationSets();
            else for (var step : block.steps())
                if (!step.isCardio()) sets += step.options().getFirst().getPrescription().getSets();
        }
        return sets;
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
