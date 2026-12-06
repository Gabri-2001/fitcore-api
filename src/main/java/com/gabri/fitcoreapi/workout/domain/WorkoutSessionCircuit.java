package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

/**
 * Independent circuit prescription in one session. Station results live exclusively
 * in ordinary exercise set logs: setNumber is the round number for that station.
 */
@Entity
@Table(name = "workout_session_circuits", uniqueConstraints =
        @UniqueConstraint(columnNames = {"workout_session_id", "first_exercise_order"}))
public class WorkoutSessionCircuit extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_session_id", nullable = false)
    private WorkoutSession workoutSession;
    @Column(name = "source_circuit_id")
    private Long sourceCircuitId;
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

    protected WorkoutSessionCircuit() {}

    WorkoutSessionCircuit(WorkoutSession session, WorkoutDayCircuit planned) {
        workoutSession = Objects.requireNonNull(session);
        sourceCircuitId = planned.getId();
        name = planned.getName();
        firstExerciseOrder = planned.getFirstExerciseOrder();
        lastExerciseOrder = planned.getLastExerciseOrder();
        rounds = planned.getRounds();
        transitionRestSeconds = planned.getTransitionRestSeconds();
        roundRestSeconds = planned.getRoundRestSeconds();
        instructions = planned.getInstructions();
        CircuitRules.validate(firstExerciseOrder,lastExerciseOrder,rounds,transitionRestSeconds,roundRestSeconds);
    }

    public record StationRound(int round, int station, int exerciseOrder, ExerciseSetLog log, int restAfterSeconds) {}
    public record Progress(long total, long performed, long skipped, StationRound next) {
        public boolean completed() { return total > 0 && performed + skipped == total; }
    }

    public List<WorkoutSessionExercise> getStations() {
        return workoutSession.getSessionExercises().stream()
                .filter(e -> e.getCircuit() == this || (getId() != null && e.getCircuit() != null
                        && getId().equals(e.getCircuit().getId())))
                .sorted(Comparator.comparingInt(WorkoutSessionExercise::getPlannedExerciseOrder)).toList();
    }

    /** Round-major order, with exactly one existing log for each station and round. */
    public List<StationRound> sequence() {
        var stations = getStations();
        int count = lastExerciseOrder-firstExerciseOrder+1;
        if (stations.size()!=count) throw new IllegalStateException("Incomplete circuit snapshot");
        var logs = new ArrayList<java.util.Map<Integer,ExerciseSetLog>>();
        for (int i=0;i<count;i++) {
            var station=stations.get(i);
            if (!Objects.equals(station.getPlannedExerciseOrder(),firstExerciseOrder+i))
                throw new IllegalStateException("Invalid circuit station order");
            var byRound=new HashMap<Integer,ExerciseSetLog>();
            for(var log:station.getSetLogs()) {
                var number=log.getSetNumber();
                if(number==null || number<1 || number>rounds || byRound.put(number,log)!=null)
                    throw new IllegalStateException("Invalid circuit round log");
            }
            if(byRound.size()!=rounds)throw new IllegalStateException("Missing circuit round log");
            logs.add(byRound);
        }
        var result=new ArrayList<StationRound>();
        for(int round=1;round<=rounds;round++)
            for(int i=0;i<count;i++)
                result.add(new StationRound(round,i+1,firstExerciseOrder+i,logs.get(i).get(round),
                        restAfter(round,i+1)));
        return List.copyOf(result);
    }

    public int restAfter(int round,int station) {
        int count=lastExerciseOrder-firstExerciseOrder+1;
        if(round<1 || round>rounds || station<1 || station>count)
            throw new IllegalArgumentException("Invalid circuit round or station");
        if(station<count)return transitionRestSeconds;
        return round<rounds?roundRestSeconds:0;
    }

    public Progress progress() {
        var sequence=sequence();
        return new Progress(sequence.size(),sequence.stream().filter(s->s.log().isCompleted()).count(),
                sequence.stream().filter(s->s.log().isCircuitSkipped()).count(),
                sequence.stream().filter(s->!s.log().isCircuitResolved()).findFirst().orElse(null));
    }

    public WorkoutSession getWorkoutSession() { return workoutSession; }
    public Long getSourceCircuitId() { return sourceCircuitId; }
    public String getName() { return name; }
    public int getFirstExerciseOrder() { return firstExerciseOrder; }
    public int getLastExerciseOrder() { return lastExerciseOrder; }
    public int getRounds() { return rounds; }
    public int getTransitionRestSeconds() { return transitionRestSeconds; }
    public int getRoundRestSeconds() { return roundRestSeconds; }
    public String getInstructions() { return instructions; }
    public boolean contains(int order) { return order>=firstExerciseOrder && order<=lastExerciseOrder; }
    public long getPlannedStationSets() { return CircuitRules.stationSets(firstExerciseOrder,lastExerciseOrder,rounds); }
    public long getPlannedRestSeconds() { return CircuitRules.restSeconds(firstExerciseOrder,lastExerciseOrder,rounds,transitionRestSeconds,roundRestSeconds); }
}
