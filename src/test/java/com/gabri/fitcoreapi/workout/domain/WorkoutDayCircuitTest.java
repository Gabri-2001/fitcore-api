package com.gabri.fitcoreapi.workout.domain;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class WorkoutDayCircuitTest {
    private WorkoutDay day(){return new WorkoutDay("Circuit",1,WorkoutDayType.MIXED);}
    private WorkoutExercise station(int order){return new WorkoutExercise(null,1,10,0,order);}
    private WorkoutDayCardioBlock cardio(int order){
        return new WorkoutDayCardioBlock(order,new CardioPrescription(CardioPrescription.Modality.WALK,
            CardioPrescription.Phase.WARM_UP,CardioPrescription.Intensity.EASY,300,300,null),null);
    }
    @Test void groupsStationsWithoutDuplicatingExercisesAndCountsRounds(){
        var d=day();d.addCardioBlock(cardio(1));
        for(int i=2;i<=5;i++)d.addWorkoutExercise(station(i));
        d.addWorkoutExercise(new WorkoutExercise(null,3,8,90,6));
        d.addCircuit("A",2,3,2,30,90,null);d.addCircuit("B",4,5,3,0,60,null);
        assertEquals(List.of(1,2,4,6),d.getExecutionBlocks().stream().map(WorkoutDay.ExecutionBlock::order).toList());
        assertEquals(13L,d.getPlannedExerciseSets());
        assertEquals(150L,d.getCircuits().getFirst().getPlannedRestSeconds());
        assertEquals(120L,d.getCircuits().getLast().getPlannedRestSeconds());
        assertEquals(5,d.getWorkoutExercises().size());
    }
    @Test void rejectsGapsCardioOverlapAndInvalidStationPrescriptions(){
        var d=day();d.addWorkoutExercise(station(1));d.addWorkoutExercise(station(3));
        assertThrows(IllegalArgumentException.class,()->d.addCircuit("Gap",1,3,2,0,0,null));
        d.addCardioBlock(cardio(2));
        assertThrows(IllegalArgumentException.class,()->d.addCircuit("Cardio",1,3,2,0,0,null));
        d.addWorkoutExercise(new WorkoutExercise(null,2,10,0,4));
        assertThrows(IllegalArgumentException.class,()->d.addCircuit("Sets",3,4,2,0,0,null));
        var e=day();for(int i=1;i<=4;i++)e.addWorkoutExercise(station(i));
        e.addCircuit("A",1,3,2,0,0,null);
        assertThrows(IllegalArgumentException.class,()->e.addCircuit("Nested",1,2,2,0,0,null));
        assertThrows(IllegalArgumentException.class,()->e.addCircuit("Overlap",3,4,2,0,0,null));
        assertThrows(IllegalArgumentException.class,()->e.addCircuit("Single",4,4,2,0,0,null));
    }
    @Test void rejectsInvalidRoundsRestAndMutationOfStationOrderOrDose(){
        var d=day();var a=station(1);var b=station(2);
        d.addWorkoutExercise(a);d.addWorkoutExercise(b);d.addWorkoutExercise(station(3));
        assertThrows(IllegalArgumentException.class,()->d.addCircuit("A",1,2,31,0,0,null));
        assertThrows(IllegalArgumentException.class,()->d.addCircuit("A",1,2,2,-1,0,null));
        d.addCircuit("A",1,2,1,30,90,null);
        assertEquals(30L,d.getCircuits().getFirst().getPlannedRestSeconds());
        assertThrows(IllegalArgumentException.class,()->a.changeOrder(3));
        assertThrows(IllegalArgumentException.class,()->a.updatePrescription(null,2,10,0));
        assertThrows(IllegalArgumentException.class,()->a.updatePrescription(null,1,10,60));
        assertThrows(IllegalArgumentException.class,()->d.addWorkoutExercise(station(1)));
        assertThrows(IllegalArgumentException.class,()->d.addCardioBlock(cardio(2)));
        assertEquals(1,a.getExerciseOrder());
        assertEquals(1,a.getSets());
    }
    @Test void rejectsRestDayAndDuplicateStationSlots(){
        var d=day();d.addWorkoutExercise(station(1));d.addWorkoutExercise(station(1));
        assertThrows(IllegalArgumentException.class,()->d.addCircuit("Duplicate",1,2,2,0,0,null));
        var rest=new WorkoutDay("Rest",1,WorkoutDayType.REST);
        assertThrows(IllegalArgumentException.class,()->rest.addCircuit("A",1,2,2,0,0,null));
    }
}
