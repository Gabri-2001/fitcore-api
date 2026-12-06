package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutDay;
import jakarta.validation.constraints.*;

public record CreateWorkoutDayCircuitRequest(
        @NotBlank @Size(max=120) String name,
        @NotNull @Min(1) Integer firstExerciseOrder,
        @NotNull @Min(2) Integer lastExerciseOrder,
        @NotNull @Min(1) @Max(30) Integer rounds,
        @NotNull @Min(0) Integer transitionRestSeconds,
        @NotNull @Min(0) Integer roundRestSeconds,
        @Size(max=1000) String instructions
) {
    public void addTo(WorkoutDay day) {
        if (firstExerciseOrder == null || lastExerciseOrder == null || rounds == null ||
                transitionRestSeconds == null || roundRestSeconds == null)
            throw new IllegalArgumentException("Faltan datos del circuito");
        day.addCircuit(name,firstExerciseOrder,lastExerciseOrder,rounds,transitionRestSeconds,roundRestSeconds,instructions);
    }
}
