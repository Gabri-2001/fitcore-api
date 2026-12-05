package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.exercise.domain.Exercise;
import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import com.gabri.fitcoreapi.exercise.domain.Laterality;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.*;
import static com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.*;

class WorkoutDayTemplateTest {
    private WorkoutDayTemplate template(WorkoutDayType type) {
        return new WorkoutDayTemplate("basic-" + type, 1, "Basic", type,
                WorkoutDayTemplate.ExperienceLevel.BEGINNER, null, "docs/beginner-workout-day-templates.md");
    }
    private ExerciseVariant variant(String code, String unit, Laterality laterality) {
        Exercise exercise = mock(Exercise.class);
        when(exercise.isActive()).thenReturn(true);
        when(exercise.getDefaultUnit()).thenReturn(unit);
        ExerciseVariant variant = mock(ExerciseVariant.class);
        when(variant.getCode()).thenReturn(code);
        when(variant.getExercise()).thenReturn(exercise);
        when(variant.getLaterality()).thenReturn(laterality);
        when(variant.isActive()).thenReturn(true);
        return variant;
    }
    private TrainingPrescription reps() {
        return new TrainingPrescription(2, REPETITIONS, 8, 12, TOTAL, 3, 4, 150);
    }

    @Test void preservesRangeAndOptionalRir() {
        assertEquals(8, reps().getTargetMin());
        assertEquals(12, reps().getTargetMax());
        assertEquals(3, reps().getTargetRirMin());
        var timed = new TrainingPrescription(2, SECONDS, 15, 25, PER_SIDE, null, null, 60);
        assertEquals(PER_SIDE, timed.getCountingMode());
        assertNull(timed.getTargetRirMin());
    }
    @Test void rejectsInvalidPrescriptions() {
        assertThrows(IllegalArgumentException.class, () -> new TrainingPrescription(2, REPETITIONS, 12, 8, TOTAL, 3, 4, 90));
        assertThrows(IllegalArgumentException.class, () -> new TrainingPrescription(0, REPETITIONS, 8, 12, TOTAL, null, null, 90));
        assertThrows(IllegalArgumentException.class, () -> new TrainingPrescription(2, REPETITIONS, 8, 12, TOTAL, 4, null, 90));
        assertThrows(IllegalArgumentException.class, () -> new TrainingPrescription(2, REPETITIONS, 8, 12, TOTAL, 4, 3, 90));
        assertThrows(IllegalArgumentException.class, () -> new TrainingPrescription(2, SECONDS, 15, 25, TOTAL, 3, 4, 60));
        assertThrows(IllegalArgumentException.class, () -> new TrainingPrescription(2, REPETITIONS, 8, 12, TOTAL, 0, 11, -1));
    }
    @Test void alternativesAreNotAdditionalSeries() {
        var t = template(WorkoutDayType.PUSH);
        var primary = variant("machine", "REPETITIONS", Laterality.BILATERAL);
        var alternative = variant("dumbbell", "REPETITIONS", Laterality.BILATERAL);
        t.addOption(1, 1, primary, reps(), null, null);
        t.addOption(1, 2, alternative, reps(), "Replacement", "Bench");
        assertEquals(2, t.getExercises().size());
        assertEquals(1, t.getPrimaryExercises().size());
        assertEquals(2, t.getPrimaryExercises().getFirst().getPrescription().getSets());
        assertThrows(IllegalArgumentException.class, () -> t.addOption(1, 3, primary, reps(), null, null));
        assertThrows(IllegalArgumentException.class, () -> t.addOption(3, 1, alternative, reps(), null, null));
        assertThrows(IllegalArgumentException.class, () -> t.addOption(2, 2, alternative, reps(), null, null));
    }
    @Test void rejectsRestContentAndIncompatibleCatalogueOptions() {
        var v = variant("press", "REPETITIONS", Laterality.BILATERAL);
        assertThrows(IllegalArgumentException.class, () -> template(WorkoutDayType.REST).addOption(1, 1, v, reps(), null, null));
        var t = template(WorkoutDayType.CORE);
        var timed = new TrainingPrescription(2, SECONDS, 15, 25, TOTAL, null, null, 60);
        assertThrows(IllegalArgumentException.class, () -> t.addOption(1, 1, v, timed, null, null));
        var perSide = new TrainingPrescription(2, REPETITIONS, 6, 8, PER_SIDE, null, null, 60);
        assertThrows(IllegalArgumentException.class, () -> t.addOption(1, 1, v, perSide, null, null));
        when(v.isRequiresCaution()).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> t.addOption(1, 1, v, reps(), null, null));
        when(v.isRequiresCaution()).thenReturn(false);
        when(v.isActive()).thenReturn(false);
        assertThrows(IllegalArgumentException.class, () -> t.addOption(1, 1, v, reps(), null, null));
        assertTrue(t.getExercises().isEmpty());
    }
}
