package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.*;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.gabri.fitcoreapi.workout.domain.TemplateCapability.*;

class TemplatePlanGenerationServiceTest {
    private final WorkoutDayTemplateRepository templates=mock(WorkoutDayTemplateRepository.class);
    private final WorkoutPlanRepository plans=mock(WorkoutPlanRepository.class);
    private final UserRepository users=mock(UserRepository.class);
    private final TemplatePlanGenerationService service=new TemplatePlanGenerationService(templates,plans,users);

    private WorkoutDayTemplate push(){
        var t=new WorkoutDayTemplate("push",2,"Push",WorkoutDayType.PUSH,WorkoutDayTemplate.ExperienceLevel.BEGINNER,null,"reviewed");
        for(int i=1;i<=2;i++){
            var e=mock(Exercise.class);var v=mock(ExerciseVariant.class);
            when(e.isActive()).thenReturn(true);when(e.getDefaultUnit()).thenReturn("REPETITIONS");
            when(e.getExerciseCategory()).thenReturn(ExerciseCategory.STRENGTH);
            when(e.getMovementPattern()).thenReturn(MovementPattern.HORIZONTAL_PUSH);
            when(v.getExercise()).thenReturn(e);when(v.isActive()).thenReturn(true);
            when(v.getLaterality()).thenReturn(Laterality.BILATERAL);when(v.getRequiredFacility()).thenReturn(RequiredFacility.NONE);
            when(v.getCode()).thenReturn(i==1?"chestPressMachinePronatedMediumGrip":"pushUpKneesBodyweight");
            t.addOption(1,i,v,new TrainingPrescription(2,TrainingPrescription.Unit.REPETITIONS,i==1?8:5,i==1?12:8,
                    TrainingPrescription.CountingMode.TOTAL,3,4,150),"Cue "+i,"Support "+i);
        }
        when(templates.findByCodeAndVersion("push",2)).thenReturn(Optional.of(t));
        return t;
    }

    @Test void materializesAlternativeDoseAndCuesAndDoesNotMutateSource(){
        var source=push();
        var request=new TemplatePlanGenerationService.Selection("push",2,Set.of(FLOOR_SPACE));
        var day=service.materializeDay(request,1).day();var exercise=day.getWorkoutExercises().getFirst();
        assertEquals("pushUpKneesBodyweight",exercise.getExerciseVariant().getCode());
        assertEquals(5,exercise.getReps());assertEquals(8,exercise.getRepsMax());
        assertEquals("Cue 2",exercise.getExecutionInstructions());assertEquals("Support 2",exercise.getRequirementNotes());
        exercise.configureExecutionCues("Edited",null);
        exercise.configureTargetExtensions(10,null,2,3);
        assertEquals("Cue 2",source.getExercises().get(1).getRationale());
        assertEquals(8,source.getExercises().get(1).getPrescription().getTargetMax());
        assertEquals("Cue 2",service.materializeDay(request,2).day().getWorkoutExercises().getFirst().getExecutionInstructions());
        verifyNoInteractions(plans,users);
    }
    @Test void refusesMissingInventoryAndUnknownVersion(){
        push();
        assertThrows(BusinessRuleException.class,()->service.materializeDay(new TemplatePlanGenerationService.Selection("push",2,Set.of()),1));
        assertThrows(ResourceNotFoundException.class,()->service.materializeDay(new TemplatePlanGenerationService.Selection("push",99,Set.of()),1));
        verifyNoInteractions(plans,users);
    }
    @Test void refusesExistingPlanAndNeverSavesPartiallyValidatedPlan(){
        var user=new User("Test","test@generation.invalid",25,null,null);
        when(users.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        var current=new WorkoutPlan(UUID.randomUUID(),"Current",null,1,true,LocalDate.of(2026,12,1),null);
        when(plans.findByUserAndActiveTrue(user)).thenReturn(Optional.of(current));
        var selected=new TemplatePlanGenerationService.Selection("push",2,Set.of(FLOOR_SPACE));
        assertThrows(BusinessRuleException.class,()->service.createInitialPlan(1L,"New",null,LocalDate.of(2026,12,6),List.of(selected)));
        assertTrue(current.isActive());verify(plans,never()).save(any(WorkoutPlan.class));verifyNoInteractions(templates);
        when(plans.findByUserAndActiveTrue(user)).thenReturn(Optional.empty());
        push();
        var blocked=new TemplatePlanGenerationService.Selection("push",2,Set.of());
        assertThrows(BusinessRuleException.class,()->service.createInitialPlan(1L,"New",null,LocalDate.of(2026,12,6),List.of(selected,blocked)));
        verify(plans,never()).save(any(WorkoutPlan.class));
        assertThrows(ResourceNotFoundException.class,()->service.createInitialPlan(99L,"New",null,LocalDate.of(2026,12,6),List.of(selected)));
    }

    @Test void explicitlySelectedAlternativeIsSharedByPreviewAndGeneration(){
        var template=push();
        var inventory=Set.of(CHEST_PRESS_MACHINE,FLOOR_SPACE);
        var report=TemplateValidationService.validate(template,inventory,Map.of(1,2));
        assertTrue(report.readyForGeneration());
        assertEquals(2,report.resolution().steps().getFirst().selected().optionOrder());
        var day=service.materializeDay(new TemplatePlanGenerationService.Selection("push",2,inventory,Map.of(1,2)),1).day();
        assertEquals("pushUpKneesBodyweight",day.getWorkoutExercises().getFirst().getExerciseVariant().getCode());
        assertEquals(5,day.getWorkoutExercises().getFirst().getReps());
        var blocked=TemplateValidationService.validate(template,Set.of(CHEST_PRESS_MACHINE),Map.of(1,2));
        assertFalse(blocked.readyForGeneration());
        assertNull(blocked.resolution().steps().getFirst().selected());
        assertTrue(blocked.issues().stream().anyMatch(i->i.code().equals("PREFERRED_OPTION_UNAVAILABLE")));
        assertThrows(BusinessRuleException.class,()->service.materializeDay(new TemplatePlanGenerationService.Selection("push",2,Set.of(CHEST_PRESS_MACHINE),Map.of(1,2)),1));
        assertThrows(BusinessRuleException.class,()->TemplateValidationService.validate(template,inventory,Map.of(1,99)));
        assertThrows(BusinessRuleException.class,()->TemplateValidationService.validate(template,inventory,Map.of(9,1)));
        assertEquals(1,TemplateValidationService.validate(template,inventory).resolution().steps().getFirst().selected().optionOrder());
    }
}
