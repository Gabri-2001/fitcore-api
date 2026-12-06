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

    private TrainingPrescription station() {
        return new TrainingPrescription(1, REPETITIONS, 8, 12, TOTAL, 3, 4, 0);
    }

    @Test void groupsStationsAndCountsRoundsExactlyOnce() {
        var t = template(WorkoutDayType.CONDITIONING);
        var a = variant("a", "REPETITIONS", Laterality.BILATERAL);
        var b = variant("b", "REPETITIONS", Laterality.BILATERAL);
        t.addCardioBlock(1, walk(CardioPrescription.Phase.WARM_UP, CardioPrescription.Intensity.EASY), null);
        for (int i=2; i<=5; i++) t.addOption(i, 1, a, station(), null, null);
        t.addCircuit("Basic", 2, 5, 2, 60, 120, null);
        t.addOption(3, 2, b, station(), null, null);
        t.addOption(6, 1, b, reps(), null, null);
        t.addCardioBlock(7, walk(CardioPrescription.Phase.COOL_DOWN, CardioPrescription.Intensity.EASY), null);
        assertEquals(java.util.List.of(1,2,6,7), t.getExecutionBlocks().stream()
                .map(WorkoutDayTemplate.ExecutionBlock::order).toList());
        var block = t.getExecutionBlocks().get(1);
        assertTrue(block.isCircuit());
        assertEquals(4, block.steps().size());
        assertEquals(2, block.steps().get(1).options().size());
        assertEquals(8L, block.circuit().getPlannedStationSets());
        assertEquals(480L, block.circuit().getPlannedRestSeconds());
        assertEquals(10L, t.getPlannedPrimarySets());
        assertEquals(7, t.getOrderedSteps().size());
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Overlap", 3, 4, 2, 60, 120, null));
        assertThrows(IllegalArgumentException.class, () -> t.addOption(4, 2, b, reps(), null, null));
    }

    @Test void rejectsInvalidCircuitMembershipAndDosage() {
        var t = template(WorkoutDayType.CONDITIONING);
        var a = variant("a", "REPETITIONS", Laterality.BILATERAL);
        t.addOption(1, 1, a, station(), null, null);
        t.addCardioBlock(2, walk(CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.MODERATE), null);
        t.addOption(3, 1, a, reps(), null, null);
        t.addOption(4, 1, a, station(), null, null);
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Cardio inside", 1, 3, 2, 60, 120, null));
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Multiple sets", 3, 4, 2, 60, 120, null));
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Missing", 4, 5, 2, 60, 120, null));
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Single", 1, 1, 2, 60, 120, null));
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Zero rounds", 3, 4, 0, 60, 120, null));
        assertThrows(IllegalArgumentException.class, () -> t.addCircuit("Negative rest", 3, 4, 2, -1, 120, null));
        assertThrows(IllegalArgumentException.class, () -> template(WorkoutDayType.REST).addCircuit("Rest", 1, 2, 2, 60, 120, null));
        assertTrue(t.getCircuits().isEmpty());
    }

    @Test void separateCircuitsAndSingleRoundHaveCorrectRecovery() {
        var t = template(WorkoutDayType.CONDITIONING);
        var a = variant("a", "REPETITIONS", Laterality.BILATERAL);
        for (int i=1; i<=4; i++) t.addOption(i, 1, a, station(), null, null);
        t.addCircuit("First", 1, 2, 1, 30, 120, null);
        t.addCircuit("Second", 3, 4, 3, 30, 120, null);
        assertEquals(2, t.getExecutionBlocks().size());
        assertEquals(8L, t.getPlannedPrimarySets());
        assertEquals(30L, t.getCircuits().getFirst().getPlannedRestSeconds());
        assertEquals(330L, t.getCircuits().getLast().getPlannedRestSeconds());
    }
}
