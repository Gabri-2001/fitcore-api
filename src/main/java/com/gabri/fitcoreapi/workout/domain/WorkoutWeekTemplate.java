package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.util.*;

/** Immutable definition of a seven-day relative cycle, not a calendar or user plan. */
@Entity
@Table(name = "workout_week_templates", uniqueConstraints =
        @UniqueConstraint(columnNames = {"code", "template_version"}))
public class WorkoutWeekTemplate extends BaseEntity {
    public static final int CYCLE_DAYS = 7;

    /** Training intents, distinct from a user's body-composition GoalType. */
    public enum ProgramGoal { GENERAL_STRENGTH, HYPERTROPHY, GENERAL_FITNESS, AEROBIC_ENDURANCE, MOBILITY, CONDITIONING }
    public enum ReviewStatus { UNDER_REVIEW, APPROVED, REVIEW_REQUIRED }
    public enum PublicationStatus { INTERNAL, PUBLISHED, RETIRED }

    public record DaySelection(int dayIndex, WorkoutDayTemplate template, String label) {
        public DaySelection {
            if (dayIndex < 1 || dayIndex > CYCLE_DAYS)
                throw new IllegalArgumentException("Week position must be 1–7");
            Objects.requireNonNull(template, "Explicit daily template version required");
            label = WorkoutDayTemplate.optionalText(label, 120);
        }
    }

    @Column(nullable = false, length = 120, updatable = false)
    private String code;
    @Column(name = "template_version", nullable = false, updatable = false)
    private int version;
    @Column(nullable = false, length = 120, updatable = false)
    private String name;
    @Column(length = 1500, updatable = false)
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(name = "experience_level", nullable = false, length = 24, updatable = false)
    private WorkoutDayTemplate.ExperienceLevel experienceLevel;
    @Column(name = "eligibility_rationale", nullable = false, length = 1000, updatable = false)
    private String eligibilityRationale;
    @Column(name = "source_reference", nullable = false, length = 500, updatable = false)
    private String sourceReference;
    @Column(length = 1500, updatable = false)
    private String instructions;
    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 24)
    private ReviewStatus reviewStatus;
    @Enumerated(EnumType.STRING)
    @Column(name = "publication_status", nullable = false, length = 24)
    private PublicationStatus publicationStatus;

    @ElementCollection
    @CollectionTable(name = "workout_week_template_goals", joinColumns = @JoinColumn(name = "week_template_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "goal", nullable = false, length = 32)
    private Set<ProgramGoal> goals = new HashSet<>();

    @OneToMany(mappedBy = "weekTemplate", cascade = CascadeType.PERSIST)
    @OrderBy("dayIndex ASC")
    private List<WorkoutWeekTemplateDay> days = new ArrayList<>();

    protected WorkoutWeekTemplate() {}

    public WorkoutWeekTemplate(String code, int version, String name, String description,
            WorkoutDayTemplate.ExperienceLevel experienceLevel, Set<ProgramGoal> goals,
            String eligibilityRationale, String sourceReference, String instructions,
            List<DaySelection> selections) {
        if (version < 1) throw new IllegalArgumentException("Template version must be positive");
        this.code = WorkoutDayTemplate.requireText(code, 120);
        this.version = version;
        this.name = WorkoutDayTemplate.requireText(name, 120);
        this.description = WorkoutDayTemplate.optionalText(description, 1500);
        this.experienceLevel = Objects.requireNonNull(experienceLevel);
        this.eligibilityRationale = WorkoutDayTemplate.requireText(eligibilityRationale, 1000);
        this.sourceReference = WorkoutDayTemplate.requireText(sourceReference, 500);
        this.instructions = WorkoutDayTemplate.optionalText(instructions, 1500);
        var chosenGoals = Set.copyOf(Objects.requireNonNull(goals));
        if (chosenGoals.isEmpty()) throw new IllegalArgumentException("At least one program goal is required");
        this.goals.addAll(chosenGoals);
        this.reviewStatus = ReviewStatus.UNDER_REVIEW;
        this.publicationStatus = PublicationStatus.INTERNAL;

        var ordered = List.copyOf(Objects.requireNonNull(selections)).stream()
                .sorted(Comparator.comparingInt(DaySelection::dayIndex)).toList();
        if (ordered.size() != CYCLE_DAYS)
            throw new IllegalArgumentException("Exactly seven positions including rest are required");
        boolean active = false;
        for (int i = 0; i < CYCLE_DAYS; i++) {
            var selection = ordered.get(i);
            if (selection.dayIndex() != i + 1)
                throw new IllegalArgumentException("Week positions must be unique and contiguous");
            var daily = selection.template();
            boolean rest = daily.getDayType() == WorkoutDayType.REST;
            if (rest != daily.getOrderedSteps().isEmpty())
                throw new IllegalArgumentException("Rest must be empty and active days must contain activity");
            if (!rest && daily.getExperienceLevel().ordinal() > experienceLevel.ordinal())
                throw new IllegalArgumentException("Daily experience exceeds program experience");
            active |= !rest;
            days.add(new WorkoutWeekTemplateDay(this, selection.dayIndex(), daily, selection.label()));
        }
        if (!active) throw new IllegalArgumentException("At least one active day is required");
    }

    public String getCode() { return code; }
    public int getVersion() { return version; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public WorkoutDayTemplate.ExperienceLevel getExperienceLevel() { return experienceLevel; }
    public String getEligibilityRationale() { return eligibilityRationale; }
    public String getSourceReference() { return sourceReference; }
    public String getInstructions() { return instructions; }
    public ReviewStatus getReviewStatus() { return reviewStatus; }
    public PublicationStatus getPublicationStatus() { return publicationStatus; }
    public Set<ProgramGoal> getGoals() { return Set.copyOf(goals); }
    public List<WorkoutWeekTemplateDay> getDays() {
        return days.stream().sorted(Comparator.comparingInt(WorkoutWeekTemplateDay::getDayIndex)).toList();
    }
    public long getActiveDayCount() { return days.stream().filter(d -> !d.isRest()).count(); }
}
