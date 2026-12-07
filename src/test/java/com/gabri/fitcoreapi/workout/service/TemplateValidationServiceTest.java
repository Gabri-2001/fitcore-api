package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import org.junit.jupiter.api.Test;
import java.util.EnumSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.gabri.fitcoreapi.exercise.domain.MovementPattern.*;
import static com.gabri.fitcoreapi.workout.domain.TemplateCapability.*;

class TemplateValidationServiceTest {
    private WorkoutDayTemplate template(WorkoutDayType type){
        return new WorkoutDayTemplate("test",1,"Test",type,WorkoutDayTemplate.ExperienceLevel.BEGINNER,null,"test source");
    }
    private ExerciseVariant variant(String code,MovementPattern pattern,ExerciseCategory category){
        var e=mock(Exercise.class);
        when(e.isActive()).thenReturn(true);
        when(e.getDefaultUnit()).thenReturn("REPETITIONS");
        when(e.getExerciseCategory()).thenReturn(category);
        when(e.getMovementPattern()).thenReturn(pattern);
        var v=mock(ExerciseVariant.class);
        when(v.getCode()).thenReturn(code);
        when(v.isActive()).thenReturn(true);
        when(v.getExercise()).thenReturn(e);
        when(v.getLaterality()).thenReturn(Laterality.BILATERAL);
        when(v.getRequiredFacility()).thenReturn(RequiredFacility.NONE);
        return v;
    }
    private TrainingPrescription dose(int sets,int min,int max,int rest){
        return new TrainingPrescription(sets,TrainingPrescription.Unit.REPETITIONS,min,max,
                TrainingPrescription.CountingMode.TOTAL,3,4,rest);
    }
    private void add(WorkoutDayTemplate t,int step,int option,ExerciseVariant v,TrainingPrescription p){
        t.addOption(step,option,v,p,"Controlled technique","Reviewed equipment");
    }
    private boolean issue(TemplateValidationService.Report r,String code){
        return r.issues().stream().anyMatch(i->i.code().equals(code));
    }
    @Test void distinguishesAvailabilityFromInvalidDefinitions(){
        var t=template(WorkoutDayType.PUSH);
        add(t,1,1,variant("chestPressMachinePronatedMediumGrip",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH),dose(2,8,12,150));
        var blocked=TemplateValidationService.validate(t,Set.of());
        assertTrue(blocked.definitionValid());assertFalse(blocked.readyForGeneration());
        assertTrue(issue(blocked,"EQUIPMENT_UNAVAILABLE"));
        assertTrue(TemplateValidationService.validate(t,Set.of(CHEST_PRESS_MACHINE)).readyForGeneration());
        var wrong=template(WorkoutDayType.PUSH);
        add(wrong,1,1,variant("legCurlMachineSeated",KNEE_FLEXION,ExerciseCategory.STRENGTH),dose(2,10,15,90));
        var invalid=TemplateValidationService.validate(wrong,EnumSet.allOf(TemplateCapability.class));
        assertFalse(invalid.definitionValid());assertFalse(invalid.readyForGeneration());
        assertNull(invalid.resolution());assertTrue(issue(invalid,"EXERCISE_CATEGORY"));
    }
    @Test void checksEveryAlternativeNotJustSelectedOption(){
        var t=template(WorkoutDayType.UPPER);
        add(t,1,1,variant("chestPressMachinePronatedMediumGrip",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH),dose(2,8,12,150));
        add(t,1,2,variant("latPulldownNeutralMediumGripToChest",VERTICAL_PULL,ExerciseCategory.STRENGTH),dose(3,8,12,150));
        var r=TemplateValidationService.validate(t,Set.of(CHEST_PRESS_MACHINE));
        assertFalse(r.definitionValid());assertTrue(issue(r,"ALTERNATIVE_PATTERN"));assertTrue(issue(r,"ALTERNATIVE_DOSE"));
    }
    @Test void doseWarningDoesNotClaimMedicalSafetyOrBlockTechnicalGeneration(){
        var t=template(WorkoutDayType.PUSH);
        add(t,1,1,variant("chestPressMachinePronatedMediumGrip",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH),dose(4,8,12,150));
        var r=TemplateValidationService.validate(t,Set.of(CHEST_PRESS_MACHINE));
        assertTrue(r.readyForGeneration());
        assertTrue(r.issues().stream().anyMatch(i->i.code().equals("BEGINNER_DOSE_REVIEW")
                &&i.severity()==TemplateValidationService.Severity.WARNING));
    }
    @Test void rejectsMissingCuesAndChangedCatalogue(){
        var t=template(WorkoutDayType.PUSH);
        var v=variant("chestPressMachinePronatedMediumGrip",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH);
        t.addOption(1,1,v,dose(2,8,12,150),null,null);
        when(v.isActive()).thenReturn(false);
        var r=TemplateValidationService.validate(t,Set.of(CHEST_PRESS_MACHINE));
        assertTrue(issue(r,"INELIGIBLE_VARIANT"));assertTrue(issue(r,"MISSING_EXECUTION_CUES"));
        assertFalse(r.definitionValid());
    }
    @Test void detectsRepeatedSelectionWithoutDeletingSlots(){
        var t=template(WorkoutDayType.PUSH);
        var v=variant("chestPressMachinePronatedMediumGrip",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH);
        add(t,1,1,v,dose(2,8,12,150));add(t,2,1,v,dose(2,8,12,150));
        var r=TemplateValidationService.validate(t,Set.of(CHEST_PRESS_MACHINE));
        assertTrue(r.definitionValid());assertFalse(r.readyForGeneration());
        assertTrue(issue(r,"DUPLICATE_SELECTED_VARIANT"));assertEquals(2,r.resolution().steps().size());
    }
    @Test void checksCardioPhaseOrderAndMixedContent(){
        var t=template(WorkoutDayType.CARDIO);
        t.addCardioBlock(1,new CardioPrescription(CardioPrescription.Modality.WALK,CardioPrescription.Phase.MAIN,
                CardioPrescription.Intensity.MODERATE,300,600,null),"Talk test");
        t.addCardioBlock(2,new CardioPrescription(CardioPrescription.Modality.WALK,CardioPrescription.Phase.WARM_UP,
                CardioPrescription.Intensity.EASY,300,300,null),"Easy");
        assertTrue(issue(TemplateValidationService.validate(t,Set.of(SAFE_WALKING_SURFACE)),"CARDIO_PHASE_ORDER"));
        var mixed=template(WorkoutDayType.MIXED);
        add(mixed,1,1,variant("chestPressMachinePronatedMediumGrip",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH),dose(2,8,12,150));
        assertTrue(issue(TemplateValidationService.validate(mixed,Set.of(CHEST_PRESS_MACHINE)),"MIXED_CONTENT"));
        assertTrue(TemplateValidationService.validate(template(WorkoutDayType.REST),Set.of()).readyForGeneration());
    }
    @Test void rechecksPersistedCircuitDoseAndDoesNotFlatten(){
        var t=template(WorkoutDayType.CONDITIONING);
        var a=variant("airSquatBodyweight",SQUAT,ExerciseCategory.STRENGTH);
        var b=variant("pushUpKneesBodyweight",HORIZONTAL_PUSH,ExerciseCategory.STRENGTH);
        var p=new TrainingPrescription(1,TrainingPrescription.Unit.REPETITIONS,8,10,TrainingPrescription.CountingMode.TOTAL,null,null,0);
        add(t,1,1,a,p);add(t,2,1,b,p);t.addCircuit("A",1,2,2,60,120,"Easy");
        var r=TemplateValidationService.validate(t,Set.of(FLOOR_SPACE,STANDING_SPACE));
        assertTrue(r.readyForGeneration());assertEquals(1,r.resolution().circuits().size());
        org.springframework.test.util.ReflectionTestUtils.setField(p,"restSeconds",30);
        assertTrue(issue(TemplateValidationService.validate(t,Set.of(FLOOR_SPACE,STANDING_SPACE)),"CIRCUIT_STATION_DOSE"));
    }
}
