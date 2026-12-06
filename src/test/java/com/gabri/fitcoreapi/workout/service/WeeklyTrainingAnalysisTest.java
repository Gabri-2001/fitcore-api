package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.muscle.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.*;
import static com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.*;
import static com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.*;

class WeeklyTrainingAnalysisTest {
    private Activation activation(String code,MuscleGroup group,MuscleRole role) {
        return new Activation(code,group,role,EvidenceLevel.HIGH,2,false,true);
    }
    private ExerciseDose dose(int step,String code,int sets,List<Activation> activation) {
        return new ExerciseDose(step,code,ExerciseCategory.STRENGTH,ContractionType.DYNAMIC,sets,REPETITIONS,
                8,12,TOTAL,false,activation);
    }
    private DayInput rest(int position) { return new DayInput(position,WorkoutDayType.REST,true,List.of(),List.of()); }
    private List<DayInput> week(DayInput... active) {
        var days=new ArrayList<DayInput>();
        for(int i=1;i<=7;i++) days.add(rest(i));
        for(var d:active) days.set(d.dayIndex()-1,d);
        return days;
    }
    private Exposure exposure(List<Exposure> values,String key) {
        return values.stream().filter(e->e.code().equals(key)).findFirst().orElseThrow();
    }

    @Test void countsEachMuscleAndGroupOncePerOccurrenceAndUsesStrongestRole() {
        var press=dose(1,"press",2,List.of(
                activation("pec-upper",MuscleGroup.CHEST,MuscleRole.PRIMARY),
                activation("pec-lower",MuscleGroup.CHEST,MuscleRole.PRIMARY),
                activation("pec-upper",MuscleGroup.CHEST,MuscleRole.SECONDARY),
                activation("triceps",MuscleGroup.TRICEPS,MuscleRole.SECONDARY),
                activation("triceps-other",MuscleGroup.TRICEPS,MuscleRole.STABILIZER),
                activation("core",MuscleGroup.CORE,MuscleRole.STABILIZER),
                new Activation("visual",MuscleGroup.CHEST,MuscleRole.PRIMARY,EvidenceLevel.HIGH,2,true,true),
                new Activation("inactive",MuscleGroup.CHEST,MuscleRole.PRIMARY,EvidenceLevel.HIGH,2,false,false)));
        var extension=dose(2,"extension",3,List.of(activation("triceps",MuscleGroup.TRICEPS,MuscleRole.PRIMARY)));
        var result=analyze(week(new DayInput(1,WorkoutDayType.PUSH,true,List.of(press,extension),List.of()),
                new DayInput(4,WorkoutDayType.PUSH,true,List.of(press),List.of())));
        var s=result.weekly();
        assertEquals(7,s.conventionalResistanceSets());
        assertEquals(7,s.totalExerciseSets());
        assertEquals(4,exposure(s.muscleGroups(),"CHEST").primarySets());
        assertEquals(4,exposure(s.muscles(),"pec-upper").primarySets());
        assertEquals(4,exposure(s.muscles(),"pec-lower").primarySets());
        var triceps=exposure(s.muscleGroups(),"TRICEPS");
        assertEquals(3,triceps.primarySets());
        assertEquals(4,triceps.secondarySets());
        assertEquals(0,triceps.stabilizerSets());
        assertEquals(5.0,triceps.estimatedWeightedSets());
        assertEquals(4,exposure(s.muscleGroups(),"CORE").stabilizerSets());
        assertEquals(0.0,exposure(s.muscleGroups(),"CORE").estimatedWeightedSets());
        assertFalse(s.muscles().stream().anyMatch(m->Set.of("visual","inactive").contains(m.code())));
        assertEquals(2,exposure(result.days().getFirst().summary().muscleGroups(),"CHEST").primarySets());
        assertEquals(2,result.scheduledActiveDays());
        assertTrue(s.noDetectedMissingMuscleMappings());
        assertEquals(List.of(2),s.mappingVersions());
    }

    @Test void separatesCircuitMobilityIsometricAndCardioAndAppliesPerSideOnlyToTargets() {
        var muscle=List.of(activation("core",MuscleGroup.CORE,MuscleRole.PRIMARY));
        var unilateral=new ExerciseDose(1,"row",ExerciseCategory.STRENGTH,ContractionType.DYNAMIC,
                2,REPETITIONS,8,12,PER_SIDE,false,muscle);
        var plank=new ExerciseDose(2,"plank",ExerciseCategory.CORE,ContractionType.ISOMETRIC,
                2,SECONDS,15,20,PER_SIDE,true,muscle);
        var mobility=new ExerciseDose(3,"rotation",ExerciseCategory.MOBILITY,ContractionType.DYNAMIC,
                1,REPETITIONS,6,8,PER_SIDE,false,muscle);
        var warmup=new CardioDose(4,CardioPrescription.Modality.WALK,CardioPrescription.Phase.WARM_UP,
                CardioPrescription.Intensity.EASY,300,300);
        var main=new CardioDose(5,CardioPrescription.Modality.WALK,CardioPrescription.Phase.MAIN,
                CardioPrescription.Intensity.MODERATE,600,1200);
        var s=analyze(week(new DayInput(1,WorkoutDayType.MIXED,true,List.of(unilateral,plank,mobility),List.of(warmup,main)))).weekly();
        assertEquals(2,s.conventionalResistanceSets());
        assertEquals(2,s.circuitStationSets());
        assertEquals(1,s.mobilitySets());
        assertEquals(5,s.totalExerciseSets());
        assertEquals(2,s.isometricSets());
        assertEquals(new Range(44,64),s.exerciseRepetitions());
        assertEquals(new Range(60,80),s.timedExerciseSeconds());
        assertEquals(new Range(900,1500),s.cardioSeconds());
        assertEquals(2,s.cardioBreakdown().size());
        assertEquals(new Range(600,1200),s.cardioBreakdown().stream().filter(c->c.intensity()==CardioPrescription.Intensity.MODERATE).findFirst().orElseThrow().durationSeconds());
        assertEquals(4,exposure(s.muscleGroups(),"CORE").primarySets());
    }

    @Test void missingAndUncertainMappingsAreExplicitNotFabricated() {
        var absent=dose(1,"absent",2,List.of());
        var onlyStabilizer=dose(2,"stabilizer",2,List.of(activation("core",MuscleGroup.CORE,MuscleRole.STABILIZER)));
        var uncertain=dose(3,"uncertain",2,List.of(new Activation("pec",MuscleGroup.CHEST,MuscleRole.PRIMARY,EvidenceLevel.REVIEW,null,false,true)));
        var s=analyze(week(new DayInput(1,WorkoutDayType.PUSH,true,List.of(absent,onlyStabilizer,uncertain),List.of()))).weekly();
        assertEquals(6,s.totalExerciseSets());
        assertEquals(2,exposure(s.muscleGroups(),"CHEST").primarySets());
        assertEquals(Set.of(MappingIssueCode.NO_USABLE_ACTIVATION,MappingIssueCode.NO_PRIMARY_OR_SECONDARY,
                MappingIssueCode.UNCERTAIN_EVIDENCE,MappingIssueCode.UNKNOWN_MAPPING_VERSION),
                new HashSet<>(s.mappingIssues().stream().map(MappingIssue::code).toList()));
        assertTrue(s.selectionComplete());
        assertFalse(s.noDetectedMissingMuscleMappings());
    }

    @Test void excludedDayIsNotSilentlyCountedAndCannotHaveDose() {
        var day=new DayInput(3,WorkoutDayType.FULL_BODY,false,List.of(),List.of());
        var result=analyze(week(day));
        assertEquals(1,result.scheduledActiveDays());
        assertEquals(0,result.includedActiveDays());
        assertFalse(result.weekly().selectionComplete());
        assertFalse(result.weekly().noDetectedMissingMuscleMappings());
        assertEquals(0,result.weekly().totalExerciseSets());
        assertFalse(result.days().get(2).included());
        assertThrows(IllegalArgumentException.class,()->new DayInput(3,WorkoutDayType.FULL_BODY,false,
                List.of(dose(1,"row",2,List.of())),List.of()));
    }

    @Test void rejectsDuplicateStepsAndInvalidWeeks() {
        var e=dose(1,"a",2,List.of());
        assertThrows(IllegalArgumentException.class,()->new DayInput(1,WorkoutDayType.PUSH,true,List.of(e,e),List.of()));
        var days=week();
        days.set(6,rest(1));
        assertThrows(IllegalArgumentException.class,()->analyze(days));
        assertThrows(IllegalArgumentException.class,()->analyze(List.of(rest(1))));
    }

    @Test void regionalCatalogueMappingsContributeOnlyToTheirExplicitGroup() {
        var press=dose(1,"press",2,List.of(
                new Activation("PECTORAL_MIDDLE",MuscleGroup.CHEST,MuscleRole.PRIMARY,EvidenceLevel.MEDIUM,3,true,true),
                new Activation("PECTORAL_UPPER",MuscleGroup.CHEST,MuscleRole.SECONDARY,EvidenceLevel.LOW,3,true,true),
                new Activation("unrelated-visual",MuscleGroup.CHEST,MuscleRole.PRIMARY,EvidenceLevel.HIGH,3,true,true)));
        var curl=dose(2,"curl",2,List.of(
                new Activation("HAMSTRINGS_REGION",MuscleGroup.HAMSTRINGS,MuscleRole.PRIMARY,EvidenceLevel.MEDIUM,3,true,true)));
        var result=analyze(week(new DayInput(1,WorkoutDayType.FULL_BODY,true,List.of(press,curl),List.of())));
        var summary=result.weekly();
        assertEquals(2,exposure(summary.muscleGroups(),"CHEST").primarySets());
        assertEquals(0,exposure(summary.muscleGroups(),"CHEST").secondarySets());
        assertEquals(2,exposure(summary.muscleGroups(),"HAMSTRINGS").primarySets());
        assertTrue(summary.muscles().isEmpty());
        assertTrue(summary.noDetectedMissingGroupMappings());
        assertFalse(summary.noDetectedMissingMuscleMappings());
        assertEquals(2,summary.mappingIssues().stream().filter(i->i.code()==MappingIssueCode.GROUP_ONLY_REGION).count());
        var chest=result.recovery().muscleGroups().stream().filter(f->f.code().equals("CHEST")).findFirst().orElseThrow();
        assertEquals(List.of(1),chest.primaryDays());
        assertEquals(2,chest.exposures().getFirst().conventionalExposureSets());
        assertTrue(result.recovery().muscles().isEmpty());
    }
}
