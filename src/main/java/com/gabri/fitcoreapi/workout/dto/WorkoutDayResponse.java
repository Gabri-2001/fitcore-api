package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutDay;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.domain.WorkoutExercise;

import java.util.Comparator;
import java.util.List;

public record WorkoutDayResponse(
        Long id,
        String name,
        Integer dayOrder,
        WorkoutDayType dayType,
        boolean dayTypeManual,
        List<WorkoutExerciseResponse> exercises,
        List<WorkoutDayCardioBlockResponse> cardioBlocks,
        List<WorkoutDayCircuitResponse> circuits,
        long plannedExerciseSets,
        String sourceTemplateCode,
        Integer sourceTemplateVersion,
        Integer weekPosition
) {
    public WorkoutDayResponse(Long id,String name,Integer dayOrder,WorkoutDayType dayType,boolean dayTypeManual,
            List<WorkoutExerciseResponse> exercises,List<WorkoutDayCardioBlockResponse> cardioBlocks,
            List<WorkoutDayCircuitResponse> circuits,long plannedExerciseSets) {
        this(id,name,dayOrder,dayType,dayTypeManual,exercises,cardioBlocks,circuits,plannedExerciseSets,null,null);
    }
    public WorkoutDayResponse(Long id,String name,Integer dayOrder,WorkoutDayType dayType,boolean dayTypeManual,
            List<WorkoutExerciseResponse> exercises,List<WorkoutDayCardioBlockResponse> cardioBlocks,
            List<WorkoutDayCircuitResponse> circuits,long plannedExerciseSets,String sourceTemplateCode,Integer sourceTemplateVersion) {
        this(id,name,dayOrder,dayType,dayTypeManual,exercises,cardioBlocks,circuits,plannedExerciseSets,sourceTemplateCode,sourceTemplateVersion,null);
    }
    public static WorkoutDayResponse from(WorkoutDay value) {
        return new WorkoutDayResponse(
                value.getId(), value.getName(), value.getDayOrder(), value.getDayType(), value.isDayTypeManual(),
                value.getWorkoutExercises().stream()
                        .sorted(Comparator.comparing(WorkoutExercise::getExerciseOrder))
                        .map(WorkoutExerciseResponse::from)
                        .toList(),
                value.getCardioBlocks().stream().map(WorkoutDayCardioBlockResponse::from).toList(),
                value.getCircuits().stream().map(WorkoutDayCircuitResponse::from).toList(),
                value.getPlannedExerciseSets(),value.getSourceTemplateCode(),value.getSourceTemplateVersion(),value.getWeekPosition()
        );
    }
}
