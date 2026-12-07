package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PersonalVolumeServiceTest {
    private ExerciseSetLog log(long id,LocalDate date,ExerciseCategory category,boolean completed,boolean circuit,
                               WorkoutSessionStatus status,Integer reps,Integer seconds){
        var row=mock(ExerciseSetLog.class);var se=mock(WorkoutSessionExercise.class);var session=mock(WorkoutSession.class);
        var variant=mock(ExerciseVariant.class);var exercise=mock(Exercise.class);
        when(row.getId()).thenReturn(id);when(row.getWorkoutSessionExercise()).thenReturn(se);
        when(se.getWorkoutSession()).thenReturn(session);when(session.getSessionDate()).thenReturn(date);
        when(session.getStatus()).thenReturn(status);when(se.getExerciseVariant()).thenReturn(variant);
        when(variant.getExercise()).thenReturn(exercise);when(exercise.getExerciseCategory()).thenReturn(category);
        when(row.isCompleted()).thenReturn(completed);when(row.getReps()).thenReturn(reps);when(row.getDurationSeconds()).thenReturn(seconds);
        if(circuit)when(se.getCircuit()).thenReturn(mock(WorkoutSessionCircuit.class));
        return row;
    }
    @Test void countsOnlyDistinctRecordedConventionalWorkFromFinalizedSessions(){
        var today=LocalDate.of(2026,12,7);var date=today.minusDays(2);var completed=WorkoutSessionStatus.COMPLETED;
        var a=log(1,date,ExerciseCategory.STRENGTH,true,false,completed,10,null);
        var b=log(2,date,ExerciseCategory.CORE,true,false,completed,null,30);
        var skipped=log(3,date,ExerciseCategory.STRENGTH,true,true,completed,8,null);
        when(skipped.isCircuitSkipped()).thenReturn(true);
        var rows=List.of(a,a,b,skipped,log(4,date,ExerciseCategory.STRENGTH,false,false,completed,10,null),
                log(5,date,ExerciseCategory.MOBILITY,true,false,completed,null,30),
                log(6,date,ExerciseCategory.STRENGTH,true,false,WorkoutSessionStatus.IN_PROGRESS,10,null),
                log(7,date,ExerciseCategory.STRENGTH,true,false,completed,null,null),
                log(8,today,ExerciseCategory.STRENGTH,true,false,completed,10,null),
                log(9,date,ExerciseCategory.STRENGTH,true,true,completed,10,null));
        assertEquals(Map.of(date,2L),PersonalVolumeService.observations(rows,today.minusDays(28),today));
    }
}
