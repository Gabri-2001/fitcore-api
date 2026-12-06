package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.user.domain.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "workout_sessions")
public class WorkoutSession extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workout_day_id")
    private WorkoutDay workoutDay;

    @Column(name = "session_date", nullable = false)
    private LocalDate sessionDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "session_category", nullable = false, length = 40)
    private WorkoutSessionCategory sessionCategory;

    @Enumerated(EnumType.STRING)
    @Column(name = "session_intensity", nullable = false, length = 40)
    private WorkoutSessionIntensity sessionIntensity;

    @Enumerated(EnumType.STRING)
    @Column(name = "training_day_type", length = 40)
    private WorkoutDayType trainingDayType;

    @Column(name = "training_day_type_manual", nullable = false)
    private boolean trainingDayTypeManual = false;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private WorkoutSessionStatus status;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(length = 1500)
    private String notes;

    @Column(name = "estimated_total_calories_burned", precision = 8, scale = 2)
    private BigDecimal estimatedTotalCaloriesBurned;

    @OneToMany(mappedBy = "workoutSession", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutSessionExercise> sessionExercises = new ArrayList<>();

    @OneToMany(mappedBy = "workoutSession", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("blockOrder ASC")
    private List<WorkoutSessionCardioBlock> cardioBlocks = new ArrayList<>();

    @OneToMany(mappedBy = "workoutSession", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("firstExerciseOrder ASC")
    private List<WorkoutSessionCircuit> circuits = new ArrayList<>();

    /** A circuit is copied from the linked day once. No measured values are initialized. */
    public WorkoutSessionCircuit addCircuit(WorkoutDayCircuit planned) {
        requireInProgress();
        if (workoutDay == null || !workoutDay.getCircuits().contains(planned))
            throw new IllegalArgumentException("Circuit must belong to the linked workout day");
        var block = workoutDay.getExecutionBlocks().stream()
                .filter(b -> b.circuit() == planned).findFirst().orElseThrow();
        if (circuits.stream().anyMatch(c -> c.getFirstExerciseOrder() <= planned.getLastExerciseOrder()
                && c.getLastExerciseOrder() >= planned.getFirstExerciseOrder()) ||
                sessionExercises.stream().anyMatch(e -> e.getPlannedExerciseOrder() != null
                        && planned.contains(e.getPlannedExerciseOrder())) ||
                cardioBlocks.stream().anyMatch(c -> planned.contains(c.getBlockOrder())))
            throw new IllegalArgumentException("Circuit positions already imported");
        var circuit = new WorkoutSessionCircuit(this, planned);
        // Build locally before modifying the aggregate, so validation failures leave no partial import.
        var stations = block.steps().stream()
                .map(step -> WorkoutSessionExercise.circuitStation(step.exercise(), circuit)).toList();
        circuits.add(circuit);
        stations.forEach(this::addSessionExercise);
        return circuit;
    }

    public List<WorkoutSessionCircuit> getCircuits() {
        return circuits.stream().sorted(java.util.Comparator.comparingInt(WorkoutSessionCircuit::getFirstExerciseOrder)).toList();
    }

    protected WorkoutSession() {
    }

    public WorkoutSession(
            LocalDate sessionDate,
            WorkoutSessionCategory sessionCategory,
            WorkoutSessionIntensity sessionIntensity,
            Integer durationMinutes,
            String notes,
            BigDecimal estimatedTotalCaloriesBurned
    ) {
        this.sessionDate = sessionDate;
        this.sessionCategory = sessionCategory;
        this.sessionIntensity = sessionIntensity;
        this.durationMinutes = durationMinutes;
        this.notes = notes;
        this.estimatedTotalCaloriesBurned = estimatedTotalCaloriesBurned;
        this.status = WorkoutSessionStatus.IN_PROGRESS;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public void setWorkoutDay(WorkoutDay workoutDay) {
        this.workoutDay = workoutDay;
    }

    public void addSessionExercise(WorkoutSessionExercise sessionExercise) {
        sessionExercises.add(sessionExercise);
        sessionExercise.setWorkoutSession(this);
    }

    /** Snapshot only: importing a plan must never populate measured results. */
    public WorkoutSessionCardioBlock addCardioBlock(WorkoutDayCardioBlock planned) {
        requireInProgress();
        var block = WorkoutSessionCardioBlock.snapshot(this, planned);
        if (cardioBlocks.stream().anyMatch(existing -> existing.getBlockOrder() == block.getBlockOrder()))
            throw new IllegalArgumentException("Duplicate session cardio order");
        cardioBlocks.add(block);
        return block;
    }

    public List<WorkoutSessionCardioBlock> getCardioBlocks() {
        return cardioBlocks.stream()
                .sorted(java.util.Comparator.comparingInt(WorkoutSessionCardioBlock::getBlockOrder))
                .toList();
    }

    public User getUser() {
        return user;
    }

    public WorkoutDay getWorkoutDay() {
        return workoutDay;
    }

    public LocalDate getSessionDate() {
        return sessionDate;
    }

    public WorkoutSessionCategory getSessionCategory() {
        return sessionCategory;
    }

    public WorkoutSessionIntensity getSessionIntensity() {
        return sessionIntensity;
    }

    public WorkoutDayType getTrainingDayType() { return trainingDayType; }

    public boolean isTrainingDayTypeManual() { return trainingDayTypeManual; }

    public void setTrainingDayClassification(WorkoutDayType type, boolean manual) {
        requireInProgress();
        if (type == WorkoutDayType.REST) {
            throw new IllegalArgumentException("REST cannot classify an actual workout session");
        }
        this.trainingDayType = type;
        this.trainingDayTypeManual = manual;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public String getNotes() {
        return notes;
    }

    public BigDecimal getEstimatedTotalCaloriesBurned() {
        return estimatedTotalCaloriesBurned;
    }

    public List<WorkoutSessionExercise> getSessionExercises() {
        return sessionExercises;
    }

    public WorkoutSessionStatus getStatus() {
        return status;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void update(
            LocalDate sessionDate,
            WorkoutSessionCategory sessionCategory,
            WorkoutSessionIntensity sessionIntensity,
            Integer durationMinutes,
            String notes,
            BigDecimal estimatedTotalCaloriesBurned
    ) {
        requireInProgress();
        if (sessionDate != null) this.sessionDate = sessionDate;
        if (sessionCategory != null) this.sessionCategory = sessionCategory;
        if (sessionIntensity != null) this.sessionIntensity = sessionIntensity;
        if (durationMinutes != null) this.durationMinutes = durationMinutes;
        if (notes != null) this.notes = notes;
        if (estimatedTotalCaloriesBurned != null) {
            this.estimatedTotalCaloriesBurned = estimatedTotalCaloriesBurned;
        }
    }

    public void complete(Instant completionTime) {
        requireInProgress();
        if (durationMinutes == null || durationMinutes < 1) {
            throw new IllegalStateException("A completed workout session requires a positive duration");
        }
        if (cardioBlocks.stream().anyMatch(b -> b.getStatus() == WorkoutSessionCardioBlock.Status.PENDING))
            throw new IllegalStateException("Resolve pending cardio blocks before completing the session");
        if (circuits.stream().anyMatch(c -> !c.progress().completed()))
            throw new IllegalStateException("Resolve circuit stations before completing the session");
        this.status = WorkoutSessionStatus.COMPLETED;
        this.completedAt = completionTime;
    }

    public void cancel() {
        requireInProgress();
        this.status = WorkoutSessionStatus.CANCELLED;
        this.completedAt = null;
    }

    public boolean isEditable() {
        return status == WorkoutSessionStatus.IN_PROGRESS;
    }

    public void requireInProgress() {
        if (!isEditable()) {
            throw new IllegalStateException("Only an in-progress workout session can be modified");
        }
    }
}
