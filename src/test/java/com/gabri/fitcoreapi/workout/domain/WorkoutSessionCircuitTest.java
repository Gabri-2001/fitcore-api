package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WorkoutSessionCircuitTest {
    private WorkoutDay day() {
        var d=new WorkoutDay("Circuit",1,WorkoutDayType.MIXED);
        var variant=mock(ExerciseVariant.class);
        var first=new WorkoutExercise(variant,1,8,0,1);
        first.configureTargetExtensions(12,null,2,4);
        d.addWorkoutExercise(first);
        d.addWorkoutExercise(new WorkoutExercise(variant,1,10,0,2));
        d.addCircuit("A",1,2,3,30,90,"Control");
        return d;
    }
    private WorkoutSession session(WorkoutDay d){
        var s=new WorkoutSession(LocalDate.of(2026,12,6),WorkoutSessionCategory.STRENGTH,
                WorkoutSessionIntensity.MODERATE,30,null,null);
        s.setWorkoutDay(d);
        return s;
    }
    @Test void initializesExactlyOneBlankLogPerStationAndRound(){
        var d=day();var s=session(d);var c=s.addCircuit(d.getCircuits().getFirst());
        assertEquals(2,s.getSessionExercises().size());
        assertEquals(6L,c.progress().total());
        assertEquals(0L,c.progress().performed());
        assertEquals(List.of(1,1,2,2,3,3),c.sequence().stream().map(WorkoutSessionCircuit.StationRound::round).toList());
        assertEquals(List.of(1,2,1,2,1,2),c.sequence().stream().map(WorkoutSessionCircuit.StationRound::station).toList());
        assertEquals(List.of(30,90,30,90,30,0),c.sequence().stream().map(WorkoutSessionCircuit.StationRound::restAfterSeconds).toList());
        assertEquals(270L,c.getPlannedRestSeconds());
        for(var step:c.sequence()){
            assertFalse(step.log().isCompleted());
            assertNull(step.log().getReps());
            assertNull(step.log().getDurationSeconds());
            assertNull(step.log().getWeight());
            assertNull(step.log().getRir());
            assertNull(step.log().getRpe());
        }
        var first=c.getStations().getFirst();
        assertEquals(12,first.getPlannedRepsMax());
        assertEquals(4,first.getPlannedRirMax());
        assertEquals(3,first.getPlannedSets());
        assertThrows(IllegalArgumentException.class,()->first.updateRestSeconds(60));
    }
    @Test void progressUsesActualLogsAndCompletionRequiresAllStations(){
        var d=day();var s=session(d);var c=s.addCircuit(d.getCircuits().getFirst());
        assertThrows(IllegalStateException.class,()->s.complete(Instant.now()));
        var first=c.sequence().getFirst().log();
        first.update(1,new BigDecimal("20"),10,2,null,true,null);
        first.getWorkoutSessionExercise().synchronizeSetSummary();
        assertEquals(1L,c.progress().performed());
        assertEquals(2,c.progress().next().station());
        for(var step:c.sequence()){
            step.log().update(step.round(),null,10,null,null,true,null);
            step.log().getWorkoutSessionExercise().synchronizeSetSummary();
        }
        assertTrue(c.progress().completed());
        assertNull(c.progress().next());
        assertEquals(3,c.getStations().getFirst().getPerformedSets());
        s.complete(Instant.now());
        assertThrows(IllegalStateException.class,()->s.addCircuit(d.getCircuits().getFirst()));
    }
    @Test void rejectsDuplicateAndForeignCircuitAndCorruptRoundLayout(){
        var d=day();var s=session(d);var planned=d.getCircuits().getFirst();
        var c=s.addCircuit(planned);
        assertThrows(IllegalArgumentException.class,()->s.addCircuit(planned));
        assertThrows(IllegalArgumentException.class,()->s.addCircuit(day().getCircuits().getFirst()));
        assertEquals(2,s.getSessionExercises().size());
        var station=c.getStations().getFirst();
        station.removeSetLog(station.getSetLogs().getFirst());
        assertThrows(IllegalStateException.class,c::progress);
    }
    @Test void snapshotPreservesTargetsAndCancellationDoesNotInventResults(){
        var d=day();var s=session(d);var c=s.addCircuit(d.getCircuits().getFirst());
        d.getWorkoutExercises().getFirst().configureTargetExtensions(20,null,1,2);
        assertEquals(12,c.getStations().getFirst().getPlannedRepsMax());
        s.cancel();
        assertEquals(0L,c.progress().performed());
        assertThrows(IllegalStateException.class,()->s.addCircuit(d.getCircuits().getFirst()));
    }
}
