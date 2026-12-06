package com.gabri.fitcoreapi.workout.domain;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class WorkoutSessionCardioBlockTest {
    private WorkoutSession session() {
        return new WorkoutSession(LocalDate.of(2026,12,6), WorkoutSessionCategory.STRENGTH,
                WorkoutSessionIntensity.MODERATE, 30, null, null);
    }

    private WorkoutDayCardioBlock planned(int order) {
        return new WorkoutDayCardioBlock(order, new CardioPrescription(
                CardioPrescription.Modality.STATIONARY_BIKE, CardioPrescription.Phase.MAIN,
                CardioPrescription.Intensity.MODERATE, 600, 900, new BigDecimal("4000.00")), "Talk test");
    }

    @Test
    void snapshotsInOrderWithoutActualResults() {
        var session = session();
        var plan = planned(3);
        var block = session.addCardioBlock(plan);
        session.addCardioBlock(planned(1));
        assertEquals(java.util.List.of(1,3), session.getCardioBlocks().stream()
                .map(WorkoutSessionCardioBlock::getBlockOrder).toList());
        assertNotSame(plan.getPrescription(), block.getPrescription());
        assertEquals(CardioPrescription.Modality.STATIONARY_BIKE, block.getPrescription().getModality());
        assertEquals(600, block.getPrescription().getDurationMinSeconds());
        assertEquals(900, block.getPrescription().getDurationMaxSeconds());
        assertEquals(new BigDecimal("4000.00"), block.getPrescription().getTargetDistanceMeters());
        assertEquals("Talk test", block.getInstructions());
        assertEquals(WorkoutSessionCardioBlock.Status.PENDING, block.getStatus());
        assertNull(block.getActualElapsedSeconds());
        assertNull(block.getActualDistanceMeters());
        assertNull(block.getActualMovingSeconds());
        assertNull(block.getAverageHeartRate());
        assertThrows(IllegalArgumentException.class, () -> session.addCardioBlock(planned(3)));
    }

    @Test
    void recordsDurationOnlyThenReplacesSameResultWithoutInventingMeasurements() {
        var session = session();
        var block = session.addCardioBlock(planned(1));
        block.recordResult(null, 750, null, null, null, null, null);
        assertEquals(WorkoutSessionCardioBlock.Status.COMPLETED, block.getStatus());
        assertEquals(750, block.getActualElapsedSeconds());
        assertNull(block.getActualDistanceMeters());
        assertNull(block.getActualMovingSeconds());
        assertNull(block.getActualStartedAt());
        block.recordResult(Instant.parse("2026-12-06T11:00:00Z"), 800, 700,
                new BigDecimal("4200.25"), 130, CardioPrescription.Intensity.EASY, "Done");
        assertEquals(1, session.getCardioBlocks().size());
        assertEquals(700, block.getActualMovingSeconds());
        assertEquals(new BigDecimal("4200.25"), block.getActualDistanceMeters());
        assertEquals(130, block.getAverageHeartRate());
        assertEquals(CardioPrescription.Intensity.EASY, block.getPerceivedIntensity());
        assertEquals(CardioPrescription.Intensity.MODERATE, block.getPrescription().getIntensity());
        assertEquals(new BigDecimal("4000.00"), block.getPrescription().getTargetDistanceMeters());
        assertThrows(IllegalStateException.class, block::skip);
    }

    @Test
    void rejectsInvalidMeasurementsBeforeMutatingTheBlock() {
        var block = session().addCardioBlock(planned(1));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 0, null,null,null,null,null));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 60, 61,null,null,null,null));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 60, 0,null,null,null,null));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 60, null,new BigDecimal("-1"),null,null,null));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 60, null,new BigDecimal("0.001"),null,null,null));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 60, null,null,261,null,null));
        assertThrows(IllegalArgumentException.class, () -> block.recordResult(null, 60, null,null,null,null,"x".repeat(1501)));
        assertEquals(WorkoutSessionCardioBlock.Status.PENDING, block.getStatus());
        assertNull(block.getActualElapsedSeconds());
    }

    @Test
    void requiresResolvingPendingBlocksAndFreezesCompletedOrCancelledSessions() {
        var session = session();
        var block = session.addCardioBlock(planned(1));
        assertThrows(IllegalStateException.class, () -> session.complete(Instant.now()));
        block.skip();
        assertEquals(WorkoutSessionCardioBlock.Status.SKIPPED, block.getStatus());
        assertNull(block.getActualElapsedSeconds());
        session.complete(Instant.now());
        assertThrows(IllegalStateException.class, () -> block.recordResult(null, 60,null,null,null,null,null));
        assertThrows(IllegalStateException.class, () -> session.addCardioBlock(planned(2)));

        var cancelled = session();
        var performed = cancelled.addCardioBlock(planned(1));
        performed.recordResult(null, 60,null,null,null,null,null);
        cancelled.cancel();
        assertEquals(60, performed.getActualElapsedSeconds());
        assertThrows(IllegalStateException.class, () -> performed.recordResult(null, 90,null,null,null,null,null));
    }
}
