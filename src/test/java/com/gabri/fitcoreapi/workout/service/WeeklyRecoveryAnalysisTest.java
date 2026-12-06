package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.*;
import static com.gabri.fitcoreapi.workout.service.WeeklyRecoveryAnalysis.*;
import static com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.REPETITIONS;
import static com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.TOTAL;

class WeeklyRecoveryAnalysisTest {
    private ExerciseDose dose(int step,String code,int sets,MuscleRole role,boolean circuit,Integer rir) {
        return new ExerciseDose(step,code,ExerciseCategory.STRENGTH,ContractionType.DYNAMIC,sets,REPETITIONS,
                8,12,TOTAL,circuit,List.of(
                new Activation("quad-a",MuscleGroup.QUADRICEPS,role,EvidenceLevel.HIGH,2,false,true),
                new Activation("quad-b",MuscleGroup.QUADRICEPS,role,EvidenceLevel.HIGH,2,false,true)),rir,rir);
    }
    private DayInput day(int index,ExerciseDose... doses) {
        return new DayInput(index,WorkoutDayType.LEGS,true,List.of(doses),List.of());
    }
    private DayInput cardio(int index,CardioPrescription.Intensity intensity,CardioPrescription.Phase phase) {
        return new DayInput(index,WorkoutDayType.CARDIO,true,List.of(),List.of(
                new CardioDose(1,CardioPrescription.Modality.WALK,phase,intensity,600,900)));
    }
    private WeeklyRecoveryAnalysis.Report recovery(DayInput... included) {
        var days=new ArrayList<DayInput>();
        for(int i=1;i<=7;i++) days.add(new DayInput(i,WorkoutDayType.REST,true,List.of(),List.of()));
        for(var d:included) days.set(d.dayIndex()-1,d);
        return WeeklyTrainingAnalysis.analyze(days).recovery();
    }
    private Frequency group(WeeklyRecoveryAnalysis.Report r) {
        return r.muscleGroups().stream().filter(f->f.code().equals("QUADRICEPS")).findFirst().orElseThrow();
    }
    @Test void frequenciesDeduplicateDaysAndDistinguishAllRoles() {
        var r=recovery(day(1,dose(1,"a",2,MuscleRole.PRIMARY,false,3),dose(2,"b",3,MuscleRole.SECONDARY,true,2)),
                day(3,dose(1,"c",4,MuscleRole.SECONDARY,false,null)),day(5,dose(1,"d",2,MuscleRole.STABILIZER,false,null)));
        var f=group(r);
        assertEquals(List.of(1),f.primaryDays());
        assertEquals(List.of(1,3),f.secondaryDays());
        assertEquals(List.of(3),f.secondaryOnlyDays());
        assertEquals(List.of(1,3),f.substantiveDays());
        assertEquals(List.of(5),f.stabilizerOnlyDays());
        var first=f.exposures().getFirst();
        assertEquals(2,first.conventionalExposureSets());
        assertEquals(3,first.circuitExposureSets());
        assertEquals(2,first.lowestPlannedRir());
        assertEquals(4,f.exposures().get(1).exposureSetsWithoutRir());
        assertNull(f.exposures().get(1).lowestPlannedRir());
        assertEquals(3.5/5.5,f.peakDayWeightedShare(),1e-10);
        assertEquals(3,r.resistanceDays());
        assertEquals(1,r.circuitDays());
        assertEquals(3,r.conventionalResistanceDays());
        assertTrue(r.overlaps().isEmpty());
    }
    @Test void detectsCycleBoundaryAndDoesNotInventRecoveryHours() {
        var r=recovery(day(1,dose(1,"a",2,MuscleRole.PRIMARY,false,3)),
                day(7,dose(1,"b",2,MuscleRole.SECONDARY,true,null)));
        var f=group(r);
        assertEquals(1,f.shortestObservedGapDays());
        assertEquals(List.of(new Gap(1,7,6,false,List.of()),new Gap(7,1,1,true,List.of())),f.observedGaps());
        var overlap=r.overlaps().stream().filter(o->o.scope()==Scope.GROUP).findFirst().orElseThrow();
        assertEquals(7,overlap.first().dayIndex());
        assertEquals(1,overlap.next().dayIndex());
        assertTrue(overlap.crossesCycleBoundary());
        assertTrue(overlap.reviewSuggested());
        assertEquals(1,r.reviews().size());
        assertEquals(2,r.overlaps().stream().filter(o->o.scope()==Scope.MUSCLE).count());
    }
    @Test void secondaryOnlyAdjacencyIsContextNotWarningAndSingleExposureRepeatsAfterSevenDays() {
        var r=recovery(day(1,dose(1,"a",2,MuscleRole.SECONDARY,false,3)),
                day(2,dose(1,"b",2,MuscleRole.SECONDARY,false,3)));
        assertFalse(r.overlaps().isEmpty());
        assertTrue(r.overlaps().stream().noneMatch(Overlap::reviewSuggested));
        assertTrue(r.reviews().isEmpty());
        var single=group(recovery(day(4,dose(1,"a",2,MuscleRole.PRIMARY,false,3))));
        assertEquals(List.of(new Gap(4,4,7,true,List.of())),single.observedGaps());
    }
    @Test void excludedPositionsRemainUnknownAndStabilizersHaveNoSubstantiveGap() {
        var r=recovery(day(1,dose(1,"a",2,MuscleRole.PRIMARY,false,3)),
                new DayInput(2,WorkoutDayType.LEGS,false,List.of(),List.of()),
                day(3,dose(1,"b",2,MuscleRole.PRIMARY,false,3)));
        assertFalse(r.selectionComplete());
        assertEquals(List.of(2),r.excludedDays());
        assertEquals(List.of(2),group(r).observedGaps().getFirst().excludedPositionsBetween());
        assertEquals(3,r.scheduledActiveDays());
        assertEquals(2,r.includedActiveDays());
        var stabilizer=group(recovery(day(1,dose(1,"s",2,MuscleRole.STABILIZER,false,null))));
        assertTrue(stabilizer.substantiveDays().isEmpty());
        assertNull(stabilizer.shortestObservedGapDays());
        assertNull(stabilizer.peakDayWeightedShare());
    }
    @Test void cardioReviewUsesMainIntensityAndKeepsSameDayAndBoundaryDistinct() {
        var strength=day(1,dose(1,"a",2,MuscleRole.PRIMARY,false,3));
        var mixed=new DayInput(1,WorkoutDayType.MIXED,true,strength.exercises(),List.of(
                new CardioDose(2,CardioPrescription.Modality.BIKE,CardioPrescription.Phase.MAIN,
                        CardioPrescription.Intensity.MODERATE,600,900)));
        var r=recovery(mixed,cardio(2,CardioPrescription.Intensity.EASY,CardioPrescription.Phase.MAIN),
                cardio(7,CardioPrescription.Intensity.VIGOROUS,CardioPrescription.Phase.MAIN));
        assertEquals(3,r.cardioOverlaps().size());
        assertEquals(3,r.cardioDays());
        assertEquals(2,r.reviews().size());
        assertEquals(Relation.SAME_DAY,r.cardioOverlaps().getFirst().relation());
        assertFalse(r.cardioOverlaps().get(1).reviewSuggested());
        assertTrue(r.cardioOverlaps().getLast().crossesCycleBoundary());
        assertTrue(recovery(strength,cardio(2,CardioPrescription.Intensity.MODERATE,CardioPrescription.Phase.WARM_UP))
                .cardioOverlaps().isEmpty());
    }
}
