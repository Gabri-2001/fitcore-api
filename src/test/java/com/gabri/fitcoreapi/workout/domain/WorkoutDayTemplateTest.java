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

    private CardioPrescription walk(CardioPrescription.Phase phase, CardioPrescription.Intensity intensity) {
        return new CardioPrescription(CardioPrescription.Modality.WALK, phase, intensity, 300, 600, null);
    }

    @Test void ordersCardioAndExerciseSlotsTogetherWithoutDuplicatingAlternatives() {
        var t = template(WorkoutDayType.MIXED);
        var primary = variant("machine", "REPETITIONS", Laterality.BILATERAL);
        var alt = variant("dumbbell", "REPETITIONS", Laterality.BILATERAL);
        t.addCardioBlock(1, walk(CardioPrescription.Phase.WARM_UP, CardioPrescription.Intensity.EASY), null);
        t.addOption(2, 1, primary, reps(), null, null);
        t.addCardioBlock(3, walk(CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.MODERATE), "Talk test");
        t.addOption(2, 2, alt, reps(), null, null);
        t.addCardioBlock(4, walk(CardioPrescription.Phase.COOL_DOWN, CardioPrescription.Intensity.EASY), null);
        assertEquals(java.util.List.of(1,2,3,4), t.getOrderedSteps().stream().map(WorkoutDayTemplate.OrderedStep::order).toList());
        assertTrue(t.getOrderedSteps().getFirst().isCardio());
        assertEquals(2, t.getOrderedSteps().get(1).options().size());
        assertEquals(1, t.getPrimaryExercises().size());
        assertNull(t.getCardioBlocks().getFirst().getPrescription().getTargetDistanceMeters());
        assertThrows(IllegalArgumentException.class, () -> t.addOption(3, 1, primary, reps(), null, null));
        assertThrows(IllegalArgumentException.class, () -> t.addCardioBlock(2, walk(CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.EASY), null));
        assertThrows(IllegalArgumentException.class, () -> t.addCardioBlock(6, walk(CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.EASY), null));
    }

    @Test void rejectsInvalidCardioAndRestContent() {
        assertThrows(IllegalArgumentException.class, () -> new CardioPrescription(CardioPrescription.Modality.WALK,
                CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.MODERATE, 601, 600, null));
        assertThrows(IllegalArgumentException.class, () -> new CardioPrescription(CardioPrescription.Modality.BIKE,
                CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.MODERATE, 600, 900, java.math.BigDecimal.ZERO));
        assertThrows(IllegalArgumentException.class, () -> new CardioPrescription(CardioPrescription.Modality.BIKE,
                CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.MODERATE, 600, 900, new java.math.BigDecimal("0.001")));
        assertThrows(IllegalArgumentException.class, () -> template(WorkoutDayType.REST).addCardioBlock(
                1, walk(CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.EASY), null));
        assertThrows(IllegalArgumentException.class, () -> template(WorkoutDayType.CARDIO).addCardioBlock(
                1, walk(CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.VIGOROUS), null));
        assertEquals("BIKE", CardioPrescription.Modality.STATIONARY_BIKE.getActivityType());
        assertEquals("TREADMILL", CardioPrescription.Modality.TREADMILL_WALK.getActivityType());
    }
}
