package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.util.Objects;

/** Repeats an inclusive, contiguous range of exercise stations. No cardio or nested circuits. */
@Entity
@Table(name = "workout_template_circuits", uniqueConstraints =
        @UniqueConstraint(columnNames = {"template_id", "first_exercise_order"}))
public class WorkoutTemplateCircuit extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false)
    private WorkoutDayTemplate template;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(name = "first_exercise_order", nullable = false)
    private int firstExerciseOrder;
    @Column(name = "last_exercise_order", nullable = false)
    private int lastExerciseOrder;
    @Column(nullable = false)
    private int rounds;
    @Column(name = "transition_rest_seconds", nullable = false)
    private int transitionRestSeconds;
    @Column(name = "round_rest_seconds", nullable = false)
    private int roundRestSeconds;
    @Column(length = 1000)
    private String instructions;

    protected WorkoutTemplateCircuit() {}

    WorkoutTemplateCircuit(WorkoutDayTemplate template, String name, int firstExerciseOrder,
            int lastExerciseOrder, int rounds, int transitionRestSeconds, int roundRestSeconds,
            String instructions) {
        this.template = Objects.requireNonNull(template);
        this.name = WorkoutDayTemplate.requireText(name, 120);
        CircuitRules.validate(firstExerciseOrder,lastExerciseOrder,rounds,transitionRestSeconds,roundRestSeconds);
        this.firstExerciseOrder = firstExerciseOrder;
        this.lastExerciseOrder = lastExerciseOrder;
        this.rounds = rounds;
        this.transitionRestSeconds = transitionRestSeconds;
        this.roundRestSeconds = roundRestSeconds;
        this.instructions = WorkoutDayTemplate.optionalText(instructions, 1000);
    }

    public String getName() { return name; }
    public int getFirstExerciseOrder() { return firstExerciseOrder; }
    public int getLastExerciseOrder() { return lastExerciseOrder; }
    public int getRounds() { return rounds; }
    public int getTransitionRestSeconds() { return transitionRestSeconds; }
    public int getRoundRestSeconds() { return roundRestSeconds; }
    public String getInstructions() { return instructions; }
    public boolean contains(int order) { return order >= firstExerciseOrder && order <= lastExerciseOrder; }
    public long getPlannedStationSets() { return CircuitRules.stationSets(firstExerciseOrder,lastExerciseOrder,rounds); }
    /** Between stations, then between rounds. No final rest and no double rest at round boundaries. */
    public long getPlannedRestSeconds() {
        return CircuitRules.restSeconds(firstExerciseOrder,lastExerciseOrder,rounds,transitionRestSeconds,roundRestSeconds);
    }
}
