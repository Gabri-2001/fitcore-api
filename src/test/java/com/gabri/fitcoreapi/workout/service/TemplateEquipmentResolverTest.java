package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static com.gabri.fitcoreapi.workout.domain.TemplateCapability.*;

class TemplateEquipmentResolverTest {
    private WorkoutDayTemplate template(){
        return new WorkoutDayTemplate("test",1,"Test",WorkoutDayType.PUSH,
                WorkoutDayTemplate.ExperienceLevel.BEGINNER,null,"test");
    }
    private ExerciseVariant variant(String code){
        var e=mock(Exercise.class);
        when(e.isActive()).thenReturn(true);
        when(e.getDefaultUnit()).thenReturn("REPETITIONS");
        var v=mock(ExerciseVariant.class);
        when(v.getCode()).thenReturn(code);
        when(v.isActive()).thenReturn(true);
        when(v.getExercise()).thenReturn(e);
        when(v.getLaterality()).thenReturn(Laterality.BILATERAL);
        when(v.getRequiredFacility()).thenReturn(RequiredFacility.NONE);
        return v;
    }
    private TrainingPrescription dose(int min,int max){
        return new TrainingPrescription(2,TrainingPrescription.Unit.REPETITIONS,min,max,
                TrainingPrescription.CountingMode.TOTAL,3,4,150);
    }
    @Test void prioritizesExplicitlyAvailableOptionsAndPreservesAlternativeDose(){
        var t=template();
        t.addOption(1,1,variant("chestPressMachinePronatedMediumGrip"),dose(8,12),null,null);
        t.addOption(1,2,variant("benchPressDumbbellFlatNeutralGrip"),dose(8,12),null,null);
        t.addOption(1,3,variant("pushUpKneesBodyweight"),dose(5,8),null,null);
        var r=TemplateEquipmentResolver.resolve(t,Set.of(DUMBBELLS,FLOOR_SPACE));
        assertTrue(r.fullyAvailable());
        assertEquals(3,r.steps().getFirst().selected().optionOrder());
        assertEquals(5,r.steps().getFirst().selected().dose().min());
        assertEquals(java.util.List.of(FLAT_BENCH),r.steps().getFirst().options().get(1).missing());
        assertEquals(2,TemplateEquipmentResolver.resolve(t,Set.of(DUMBBELLS,FLAT_BENCH,FLOOR_SPACE))
                .steps().getFirst().selected().optionOrder());
        assertEquals(1,TemplateEquipmentResolver.resolve(t,Set.of(CHEST_PRESS_MACHINE,DUMBBELLS,FLAT_BENCH,FLOOR_SPACE))
                .steps().getFirst().selected().optionOrder());
    }
    @Test void refusesUnknownInactiveOrCautionVariantsEvenWithAllCapabilities(){
        var t=template();
        var unknown=variant("unreviewed");
        var inactive=variant("chestPressMachinePronatedMediumGrip");
        var caution=variant("benchPressDumbbellFlatNeutralGrip");
        t.addOption(1,1,unknown,dose(8,12),null,null);
        t.addOption(1,2,inactive,dose(8,12),null,null);
        t.addOption(1,3,caution,dose(8,12),null,null);
        when(inactive.isActive()).thenReturn(false);
        when(caution.isRequiresCaution()).thenReturn(true);
        var result=TemplateEquipmentResolver.resolve(t,java.util.EnumSet.allOf(TemplateCapability.class));
        assertFalse(result.fullyAvailable());
        assertEquals(java.util.List.of(1),result.blockedOrders());
        assertNull(result.steps().getFirst().selected());
        assertEquals(TemplateEquipmentResolver.Status.UNREVIEWED_REQUIREMENTS,result.steps().getFirst().options().getFirst().status());
        assertEquals(TemplateEquipmentResolver.Status.INELIGIBLE_VARIANT,result.steps().getFirst().options().get(1).status());
        assertEquals(TemplateEquipmentResolver.Status.INELIGIBLE_VARIANT,result.steps().getFirst().options().get(2).status());
    }
    @Test void requiresAttachmentsAndCatalogueFacilitiesIndependently(){
        var t=template();
        var v=variant("tricepsPushdownCableRope");
        t.addOption(1,1,v,dose(10,15),null,null);
        var r=TemplateEquipmentResolver.resolve(t,Set.of(HIGH_CABLE,STANDING_SPACE));
        assertEquals(java.util.List.of(ROPE_ATTACHMENT),r.steps().getFirst().options().getFirst().missing());
        when(v.getRequiredFacility()).thenReturn(RequiredFacility.WALL);
        assertFalse(TemplateEquipmentResolver.resolve(t,Set.of(HIGH_CABLE,STANDING_SPACE,ROPE_ATTACHMENT)).fullyAvailable());
        assertTrue(TemplateEquipmentResolver.resolve(t,Set.of(HIGH_CABLE,STANDING_SPACE,ROPE_ATTACHMENT,WALL)).fullyAvailable());
        assertThrows(NullPointerException.class,()->TemplateEquipmentResolver.resolve(t,null));
    }
}
