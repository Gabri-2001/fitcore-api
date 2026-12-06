package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutDayCircuit;

public record WorkoutDayCircuitResponse(Long id,String name,int firstExerciseOrder,int lastExerciseOrder,
        int rounds,int transitionRestSeconds,int roundRestSeconds,String instructions,
        int stationCount,long plannedStationSets,long plannedRestSeconds) {
    public static WorkoutDayCircuitResponse from(WorkoutDayCircuit c) {
        return new WorkoutDayCircuitResponse(c.getId(),c.getName(),c.getFirstExerciseOrder(),c.getLastExerciseOrder(),
                c.getRounds(),c.getTransitionRestSeconds(),c.getRoundRestSeconds(),c.getInstructions(),
                c.getLastExerciseOrder()-c.getFirstExerciseOrder()+1,c.getPlannedStationSets(),c.getPlannedRestSeconds());
    }
}
