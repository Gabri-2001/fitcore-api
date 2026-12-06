package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCircuit;
import java.time.Instant;
import java.util.List;

public record WorkoutSessionCircuitResponse(
        Long id, Long sourceCircuitId, String name,int firstExerciseOrder,int lastExerciseOrder,
        int rounds,int transitionRestSeconds,int roundRestSeconds,String instructions,
        long total,long performed,long skipped,boolean resolved,Step next,
        List<WorkoutSessionExerciseResponse> stations,List<Step> sequence) {
    public record Step(int round,int station,int exerciseOrder,Long sessionExerciseId,
            String status,int restAfterSeconds,Instant resolvedAt,ExerciseSetLogResponse result) {
        static Step from(WorkoutSessionCircuit.StationRound step) {
            var log=step.log();
            return new Step(step.round(),step.station(),step.exerciseOrder(),
                    log.getWorkoutSessionExercise().getId(),
                    log.isCompleted()?"COMPLETED":log.isCircuitSkipped()?"SKIPPED":"PENDING",
                    step.restAfterSeconds(),log.getCircuitResolvedAt(),ExerciseSetLogResponse.from(log));
        }
    }
    public static WorkoutSessionCircuitResponse from(WorkoutSessionCircuit c) {
        var p=c.progress();
        return new WorkoutSessionCircuitResponse(c.getId(),c.getSourceCircuitId(),c.getName(),
                c.getFirstExerciseOrder(),c.getLastExerciseOrder(),c.getRounds(),c.getTransitionRestSeconds(),
                c.getRoundRestSeconds(),c.getInstructions(),p.total(),p.performed(),p.skipped(),p.completed(),
                p.next()==null?null:Step.from(p.next()),
                c.getStations().stream().map(WorkoutSessionExerciseResponse::from).toList(),
                c.sequence().stream().map(Step::from).toList());
    }
}
