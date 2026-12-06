package com.gabri.fitcoreapi.workout.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gabri.fitcoreapi.exercise.domain.MovementPattern;
import com.gabri.fitcoreapi.workout.domain.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.service.SessionDurationEstimator.*;
import static com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.*;

class SessionDurationEstimatorTest {
    @Test void matchesSharedEditorFixtures() throws Exception {
        try(var stream=getClass().getResourceAsStream("/session-duration-parity.json")) {
            for(var f:new ObjectMapper().readTree(stream)) {
                var exercises=new ArrayList<ExerciseTiming>();
                for(var e:f.get("exercises")) exercises.add(new ExerciseTiming(e.get("sets").asInt(),
                        TrainingPrescription.Unit.valueOf(e.get("unit").asText()),e.get("min").asInt(),e.get("max").asInt(),
                        TrainingPrescription.CountingMode.valueOf(e.get("countingMode").asText()),e.get("restSeconds").asInt(),
                        restCategory(MovementPattern.valueOf(e.get("pattern").asText())),e.has("circuitKey")?e.get("circuitKey").asInt():null));
                var cardio=new ArrayList<CardioDose>();
                for(var c:f.get("cardio")) cardio.add(new CardioDose(cardio.size()+1,CardioPrescription.Modality.WALK,
                        CardioPrescription.Phase.MAIN,CardioPrescription.Intensity.MODERATE,c.get("minSeconds").asInt(),c.get("maxSeconds").asInt()));
                var r=estimate(exercises,cardio,f.get("circuitRest").asLong());
                var expected=f.get("expected");var name=f.get("name").asText();
                assertEquals(expected.get(0).asLong(),r.seconds().min(),name);
                assertEquals(expected.get(1).asLong(),r.seconds().max(),name);
                assertEquals(expected.get(2).asLong(),r.assumedRestPeriods(),name);
                assertEquals(expected.get(3).asLong(),r.configuredRestPeriods(),name);
                assertEquals(expected.get(4).asInt(),r.exerciseBlocks(),name);
            }
        }
    }
    @Test void excludedDaysAreNotZeroEstimatesAndWeeklySecondsAreNotRounded() {
        var days=new ArrayList<DayEstimate>();
        for(int i=1;i<=7;i++) days.add(new DayEstimate(i,i==3?null:new Estimate(new Range(31,59),0,0,0,1)));
        var r=week(days);
        assertFalse(r.complete());
        assertNull(r.days().get(2).estimate());
        assertEquals(new Range(186,354),r.includedSeconds());
        assertThrows(IllegalArgumentException.class,()->week(List.of(days.getFirst())));
    }
}
