package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "workout_days")
public class WorkoutDay extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_plan_id", nullable = false)
    private WorkoutPlan workoutPlan;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "day_order", nullable = false)
    private Integer dayOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_type", nullable = false, length = 40)
    private WorkoutDayType dayType;

    // Legacy plans default to manual, preserving their explicitly chosen label.
    @Column(name = "day_type_manual", nullable = false)
    private boolean dayTypeManual = true;

    @OneToMany(mappedBy = "workoutDay", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutExercise> workoutExercises = new ArrayList<>();

    @OneToMany(mappedBy = "workoutDay", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutDayCardioBlock> cardioBlocks = new ArrayList<>();

    public List<WorkoutDayCardioBlock> getCardioBlocks() {
        return cardioBlocks.stream().sorted(java.util.Comparator.comparingInt(WorkoutDayCardioBlock::getBlockOrder)).toList();
    }

    public void addCardioBlock(WorkoutDayCardioBlock block) {
        java.util.Objects.requireNonNull(block);
        if (dayType == WorkoutDayType.REST)
            throw new IllegalArgumentException("Un día de descanso no admite cardio planificado");
        if (cardioBlocks.stream().anyMatch(b -> b.getBlockOrder() == block.getBlockOrder())
                || workoutExercises.stream().anyMatch(e -> java.util.Objects.equals(e.getExerciseOrder(), block.getBlockOrder())))
            throw new IllegalArgumentException("La posición del cardio está duplicada");
        block.setWorkoutDay(this);
        cardioBlocks.add(block);
    }

    protected WorkoutDay() {
    }

    public WorkoutDay(String name, Integer dayOrder, WorkoutDayType dayType) {
        this.name = name;
        this.dayOrder = dayOrder;
        this.dayType = dayType;
    }

    public void setWorkoutPlan(WorkoutPlan workoutPlan) {
        this.workoutPlan = workoutPlan;
    }

    public void addWorkoutExercise(WorkoutExercise workoutExercise) {
        if (cardioBlocks.stream().anyMatch(b -> java.util.Objects.equals(b.getBlockOrder(), workoutExercise.getExerciseOrder())))
            throw new IllegalArgumentException("La posición del ejercicio coincide con un bloque de cardio");
        workoutExercises.add(workoutExercise);
        workoutExercise.setWorkoutDay(this);
    }

    public WorkoutPlan getWorkoutPlan() {
        return workoutPlan;
    }

    public String getName() {
        return name;
    }

    public Integer getDayOrder() {
        return dayOrder;
    }

    public WorkoutDayType getDayType() {
        return dayType;
    }

    public boolean isDayTypeManual() { return dayTypeManual; }
    public void setDayTypeManual(boolean manual) { this.dayTypeManual = manual; }

    public List<WorkoutExercise> getWorkoutExercises() {
        return workoutExercises;
    }

    public void changeOrder(Integer dayOrder) {
        if (dayOrder == null || dayOrder < 1) {
            throw new IllegalArgumentException("Workout day order must be greater than zero");
        }
        this.dayOrder = dayOrder;
    }
}
