package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.WorkoutPlan;
import com.gabri.fitcoreapi.workout.domain.WorkoutDay;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.domain.WorkoutExercise;
import com.gabri.fitcoreapi.exercise.domain.Exercise;
import com.gabri.fitcoreapi.exercise.domain.ExerciseVariant;
import com.gabri.fitcoreapi.exercise.repository.ExerciseVariantRepository;
import com.gabri.fitcoreapi.workout.repository.WorkoutDayRepository;
import com.gabri.fitcoreapi.workout.repository.WorkoutExerciseRepository;
import com.gabri.fitcoreapi.workout.repository.WorkoutPlanRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkoutPlanServiceTest {

    @Mock
    private WorkoutPlanRepository workoutPlanRepository;

    @Mock
    private UserRepository userRepository;

    @Mock private ExerciseVariantRepository exerciseVariantRepository;
    @Mock private WorkoutDayRepository workoutDayRepository;
    @Mock private WorkoutExerciseRepository workoutExerciseRepository;

    @Mock private TemplatePlanGenerationService templateGenerator;

    @InjectMocks
    private WorkoutPlanService workoutPlanService;

    @Test
    void shouldCreateFirstWorkoutPlanWithVersionOne() {
        User user = new User("Gabriel", "gabriel@test.com", 24, null, null);

        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByUserAndActiveTrue(user)).thenReturn(Optional.empty());
        when(workoutPlanRepository.save(any(WorkoutPlan.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WorkoutPlan created = workoutPlanService.createWorkoutPlan(
                1L,
                "Push Pull Legs",
                "Initial plan",
                LocalDate.of(2026, 4, 25)
        );

        assertEquals(1, created.getVersion());
        assertTrue(created.isActive());
        assertNotNull(created.getPlanGroupId());
        assertNull(created.getPreviousPlan());
    }

    @Test
    void shouldCreateNewWorkoutPlanVersionUsingSamePlanGroupId() {
        User user = new User("Gabriel", "gabriel@test.com", 24, null, null);

        UUID groupId = UUID.randomUUID();
        WorkoutPlan previous = new WorkoutPlan(
                groupId,
                "Push Pull Legs",
                "Initial plan",
                1,
                true,
                LocalDate.of(2026, 4, 1),
                null
        );
        previous.setUser(user);

        LocalDate newStartDate = LocalDate.of(2026, 5, 1);

        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByUserAndActiveTrue(user)).thenReturn(Optional.of(previous));
        when(workoutPlanRepository.save(any(WorkoutPlan.class))).thenAnswer(invocation -> invocation.getArgument(0));

        WorkoutPlan created = workoutPlanService.createWorkoutPlan(
                1L,
                "Push Pull Legs v2",
                "Updated plan",
                newStartDate
        );

        assertEquals(2, created.getVersion());
        assertEquals(groupId, created.getPlanGroupId());
        assertEquals(previous, created.getPreviousPlan());

        assertFalse(previous.isActive());
        assertEquals(newStartDate.minusDays(1), previous.getEndDate());
    }

    @Test
    void shouldPersistAndReturnTheRequestedExerciseOrder() {
        User user = new User("Gabriel", "gabriel@test.com", 24, null, null);
        WorkoutPlan plan = new WorkoutPlan(UUID.randomUUID(), "Upper", null, 1, true,
                LocalDate.of(2026, 8, 2), null);
        plan.setUser(user);
        ReflectionTestUtils.setField(plan, "id", 20L);

        WorkoutDay day = new WorkoutDay("Upper day", 1, WorkoutDayType.UPPER);
        plan.addWorkoutDay(day);
        ReflectionTestUtils.setField(day, "id", 30L);
        WorkoutExercise first = workoutExercise(101L, "firstVariant", 1);
        WorkoutExercise second = workoutExercise(102L, "secondVariant", 2);
        day.addWorkoutExercise(first);
        day.addWorkoutExercise(second);

        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByIdAndUser(20L, user)).thenReturn(Optional.of(plan));
        when(workoutDayRepository.findByIdAndWorkoutPlanIdAndWorkoutPlanUserId(30L, 20L, 1L))
                .thenReturn(Optional.of(day));
        when(workoutExerciseRepository.findByWorkoutDayOrderByExerciseOrder(day))
                .thenReturn(java.util.List.of(first, second));

        var response = workoutPlanService.reorderExercises(1L, 20L, 30L, java.util.List.of(102L, 101L));

        assertEquals("secondVariant", response.exercises().getFirst().exerciseVariantCode());
        assertEquals(1, second.getExerciseOrder());
        assertEquals(2, first.getExerciseOrder());
        verify(workoutExerciseRepository).saveAll(java.util.List.of(first, second));
    }

    private WorkoutExercise workoutExercise(Long id, String variantCode, int order) {
        ExerciseVariant variant = mock(ExerciseVariant.class);
        Exercise exercise = mock(Exercise.class);
        when(variant.getCode()).thenReturn(variantCode);
        when(variant.getName()).thenReturn(variantCode);
        when(variant.getExercise()).thenReturn(exercise);
        when(exercise.getCode()).thenReturn("exercise");
        WorkoutExercise value = new WorkoutExercise(variant, 3, 10, 90, order);
        ReflectionTestUtils.setField(value, "id", id);
        return value;
    }

    @Test
    void createAndDuplicatePreserveExtendedTargets() throws Exception {
        User user = new User("Test", "range@test.com", 24, null, null);
        var variant = mock(ExerciseVariant.class);
        var base = mock(Exercise.class);
        when(variant.getExercise()).thenReturn(base);
        when(base.getDefaultUnit()).thenReturn("REPETITIONS");
        when(exerciseVariantRepository.findByCodeAndActiveTrue("press")).thenReturn(Optional.of(variant));
        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByUserAndActiveTrue(user)).thenReturn(Optional.empty());
        when(workoutPlanRepository.save(any(WorkoutPlan.class))).thenAnswer(i -> i.getArgument(0));
        var request = new com.fasterxml.jackson.databind.ObjectMapper().readValue("""
                {"name":"Push","dayOrder":1,"dayType":"PUSH","exercises":[
                {"exerciseVariantCode":"press","sets":2,"reps":8,"repsMax":12,
                 "targetRirMin":3,"targetRirMax":4,"restSeconds":150,"exerciseOrder":1}]}
                """, com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        var first = workoutPlanService.createWorkoutPlan(1L,"Plan",null,LocalDate.of(2026,12,1),java.util.List.of(request));
        var stored = first.getWorkoutDays().getFirst().getWorkoutExercises().getFirst();
        assertEquals(8, stored.getReps());
        assertEquals(12, stored.getRepsMax());
        assertEquals(3, stored.getTargetRirMin());
        assertEquals(4, stored.getTargetRirMax());
        when(workoutPlanRepository.findByIdAndUser(42L,user)).thenReturn(Optional.of(first));
        var copy = workoutPlanService.duplicateWorkoutPlan(1L,42L,"Copy",LocalDate.of(2026,12,2));
        var copied = copy.getWorkoutDays().getFirst().getWorkoutExercises().getFirst();
        assertNotSame(stored,copied);
        assertEquals(12,copied.getRepsMax());
        assertEquals(4,copied.getTargetRirMax());
        var revised = workoutPlanService.reviseWorkoutPlan(1L,42L,"Revised",null,LocalDate.of(2026,12,3),java.util.List.of(request));
        assertEquals(12,revised.getWorkoutDays().getFirst().getWorkoutExercises().getFirst().getRepsMax());
    }

    @Test
    void rejectsInvalidRangesAndPreservesLegacyCopy() {
        var variant = mock(ExerciseVariant.class);
        var exercise = new WorkoutExercise(variant,2,8,90,1);
        assertThrows(IllegalArgumentException.class, () -> exercise.configureTargetExtensions(7,null,null,null));
        assertThrows(IllegalArgumentException.class, () -> exercise.configureTargetExtensions(null,30,null,null));
        assertThrows(IllegalArgumentException.class, () -> exercise.configureTargetExtensions(null,null,4,3));
        assertThrows(IllegalArgumentException.class, () -> exercise.configureTargetExtensions(null,null,3,null));
        assertFalse(exercise.copyPrescription().hasExtendedTargets());
        var timed = new WorkoutExercise(variant,2,null,60,1,20,null);
        timed.configureTargetExtensions(null,30,null,null);
        assertEquals(30,timed.copyPrescription().getTargetDurationMaxSeconds());
        assertThrows(IllegalArgumentException.class, () -> timed.configureTargetExtensions(null,30,3,4));
    }

    @Test
    void equalTargetBoundsAreCanonicalFixedPrescriptions() {
        var variant = mock(ExerciseVariant.class);
        var exercise = new WorkoutExercise(variant, 3, 10, 90, 1);
        exercise.configureTargetExtensions(10, null, null, null);
        assertEquals(10, exercise.getReps());
        assertNull(exercise.getRepsMax());
        assertFalse(exercise.hasExtendedTargets());
        assertNull(exercise.copyPrescription().getRepsMax());

        exercise.configureTargetExtensions(10, null, 2, 2);
        assertNull(exercise.getRepsMax());
        assertEquals(2, exercise.getTargetRirMin());
        assertEquals(2, exercise.getTargetRirMax());

        var timed = new WorkoutExercise(variant, 3, null, 90, 1, 45, null);
        timed.configureTargetExtensions(null, 45, null, null);
        assertEquals(45, timed.getTargetDurationSeconds());
        assertNull(timed.getTargetDurationMaxSeconds());
        assertFalse(timed.hasExtendedTargets());
        assertThrows(IllegalArgumentException.class,
                () -> timed.configureTargetExtensions(null, 44, null, null));
    }

    @Test
    void cardioPlanCreationAndDuplicationPreserveOrderedBlocks() throws Exception {
        User user = new User("Test", "cardio@test.com", 24, null, null);
        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByUserAndActiveTrue(user)).thenReturn(Optional.empty());
        when(workoutPlanRepository.save(any(WorkoutPlan.class))).thenAnswer(i -> i.getArgument(0));
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var request = mapper.readValue("""
                {"name":"Cardio","dayOrder":1,"dayType":"CARDIO","exercises":[],
                 "cardioBlocks":[{"blockOrder":1,"modality":"WALK","phase":"MAIN",
                 "intensity":"MODERATE","durationMinSeconds":600,"durationMaxSeconds":1200}]}
                """, com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        var first=workoutPlanService.createWorkoutPlan(1L,"Plan",null,LocalDate.of(2026,12,1),java.util.List.of(request));
        var block=first.getWorkoutDays().getFirst().getCardioBlocks().getFirst();
        assertEquals(1200,block.getPrescription().getDurationMaxSeconds());
        when(workoutPlanRepository.findByIdAndUser(42L,user)).thenReturn(Optional.of(first));
        var copy=workoutPlanService.duplicateWorkoutPlan(1L,42L,"Copy",LocalDate.of(2026,12,2));
        var copied=copy.getWorkoutDays().getFirst().getCardioBlocks().getFirst();
        assertNotSame(block,copied);
        assertNotSame(block.getPrescription(),copied.getPrescription());
        assertEquals(1200,copied.getPrescription().getDurationMaxSeconds());
        var oldRequest=mapper.readValue("""
                {"name":"Cardio","dayOrder":1,"dayType":"CARDIO","exercises":[]}
                """,com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->workoutPlanService.reviseWorkoutPlan(1L,42L,"Revised",null,LocalDate.of(2026,12,3),java.util.List.of(oldRequest)));
    }

    private com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest circuitDay(String rounds) throws Exception {
        return new com.fasterxml.jackson.databind.ObjectMapper().readValue("""
                {"name":"Mixed","dayOrder":1,"dayType":"MIXED","exercises":[
                {"exerciseVariantCode":"press","sets":1,"reps":8,"repsMax":12,"targetRirMin":3,"targetRirMax":4,"restSeconds":0,"exerciseOrder":2},
                {"exerciseVariantCode":"press","sets":1,"reps":10,"restSeconds":0,"exerciseOrder":3}],
                "cardioBlocks":[{"blockOrder":1,"modality":"WALK","phase":"WARM_UP","intensity":"EASY","durationMinSeconds":300,"durationMaxSeconds":300}],
                "circuits":[{"name":"A","firstExerciseOrder":2,"lastExerciseOrder":3,"rounds":%s,"transitionRestSeconds":30,"roundRestSeconds":90,"instructions":"Easy"}]}
                """.formatted(rounds),com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
    }

    @Test
    void createsCopiesAndRevisesCircuitWithoutFlatteningOrChangingOriginal() throws Exception {
        User user=new User("Test","circuit@test.com",24,null,null);
        var variant=mock(ExerciseVariant.class);
        var base=mock(Exercise.class);
        when(variant.getExercise()).thenReturn(base);
        when(base.getDefaultUnit()).thenReturn("REPETITIONS");
        when(exerciseVariantRepository.findByCodeAndActiveTrue("press")).thenReturn(Optional.of(variant));
        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByUserAndActiveTrue(user)).thenReturn(Optional.empty());
        when(workoutPlanRepository.save(any(WorkoutPlan.class))).thenAnswer(i->i.getArgument(0));
        var first=workoutPlanService.createWorkoutPlan(1L,"Plan",null,LocalDate.of(2026,12,1),java.util.List.of(circuitDay("3")));
        var original=first.getWorkoutDays().getFirst();
        assertEquals(6L,original.getPlannedExerciseSets());
        assertEquals(270L,original.getCircuits().getFirst().getPlannedRestSeconds());
        when(workoutPlanRepository.findByIdAndUser(42L,user)).thenReturn(Optional.of(first));
        var copied=workoutPlanService.duplicateWorkoutPlan(1L,42L,"Copy",LocalDate.of(2026,12,2)).getWorkoutDays().getFirst();
        assertNotSame(original.getCircuits().getFirst(),copied.getCircuits().getFirst());
        assertNotSame(original.getWorkoutExercises().getFirst(),copied.getWorkoutExercises().getFirst());
        assertEquals(12,copied.getWorkoutExercises().getFirst().getRepsMax());
        assertEquals(4,copied.getWorkoutExercises().getFirst().getTargetRirMax());
        assertEquals(1,copied.getCardioBlocks().getFirst().getBlockOrder());
        assertEquals("Easy",copied.getCircuits().getFirst().getInstructions());
        var revised=workoutPlanService.reviseWorkoutPlan(1L,42L,"V2",null,LocalDate.of(2026,12,3),java.util.List.of(circuitDay("2")));
        assertEquals(2,revised.getVersion());
        assertEquals(4L,revised.getWorkoutDays().getFirst().getPlannedExerciseSets());
        assertEquals(3,original.getCircuits().getFirst().getRounds());
        assertFalse(first.isActive());
    }

    @Test
    void rejectsLegacyRevisionAndInvalidCircuitBeforeDeactivatingOriginal() throws Exception {
        User user=new User("Test","guard@test.com",24,null,null);
        var variant=mock(ExerciseVariant.class);
        var base=mock(Exercise.class);
        when(variant.getExercise()).thenReturn(base);
        when(base.getDefaultUnit()).thenReturn("REPETITIONS");
        when(exerciseVariantRepository.findByCodeAndActiveTrue("press")).thenReturn(Optional.of(variant));
        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        var plan=new WorkoutPlan(UUID.randomUUID(),"Plan",null,1,true,LocalDate.of(2026,12,1),null);
        plan.setUser(user);
        var day=new WorkoutDay("Circuit",1,WorkoutDayType.MIXED);
        day.addWorkoutExercise(new WorkoutExercise(variant,1,10,0,1));
        day.addWorkoutExercise(new WorkoutExercise(variant,1,10,0,2));
        day.addCircuit("A",1,2,2,0,0,null);
        plan.addWorkoutDay(day);
        when(workoutPlanRepository.findByIdAndUser(42L,user)).thenReturn(Optional.of(plan));
        when(workoutPlanRepository.findByUserAndActiveTrue(user)).thenReturn(Optional.of(plan));
        var legacy=new com.fasterxml.jackson.databind.ObjectMapper().readValue(
                "{\"name\":\"Old\",\"dayOrder\":1,\"dayType\":\"MIXED\"}",
                com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->workoutPlanService.reviseWorkoutPlan(1L,42L,"Old",null,LocalDate.of(2026,12,2),java.util.List.of(legacy)));
        assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->workoutPlanService.createWorkoutPlan(1L,"Old",null,LocalDate.of(2026,12,2),java.util.List.of(legacy)));
        var invalid=circuitDay("31");
        assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->workoutPlanService.reviseWorkoutPlan(1L,42L,"Invalid",null,LocalDate.of(2026,12,2),java.util.List.of(invalid)));
        assertTrue(plan.isActive());
        verify(workoutPlanRepository,never()).save(any());
    }

    @Test
    void generatedOriginIsCopiedOnlyFromAnOwnedSourceDayAndLegacyEditorIsGuarded() throws Exception {
        var user=new User("Test","origin@test.invalid",25,null,null);
        var plan=new WorkoutPlan(UUID.randomUUID(),"Plan",null,1,true,LocalDate.of(2026,12,1),null);
        plan.setUser(user);
        var day=new WorkoutDay("Rest",1,WorkoutDayType.REST);
        day.recordTemplateOrigin("fitcore-beginner-rest",2);
        ReflectionTestUtils.setField(day,"id",40L);
        plan.addWorkoutDay(day);
        when(userRepository.findForTemplatePlanUpdate(1L)).thenReturn(Optional.of(user));
        when(workoutPlanRepository.findByIdAndUser(42L,user)).thenReturn(Optional.of(plan));
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        var legacy=mapper.readValue("""
                {"name":"Rest","dayOrder":1,"dayType":"REST","exercises":[]}
                """,com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->workoutPlanService.reviseWorkoutPlan(1L,42L,"New",null,LocalDate.of(2026,12,2),java.util.List.of(legacy)));
        var foreign=mapper.readValue("""
                {"name":"Rest","dayOrder":1,"dayType":"REST","exercises":[],"sourceDayId":99,"preservesTemplateMetadata":true}
                """,com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->workoutPlanService.reviseWorkoutPlan(1L,42L,"New",null,LocalDate.of(2026,12,2),java.util.List.of(foreign)));
        assertTrue(plan.isActive());
        var owned=mapper.readValue("""
                {"name":"Rest edited","dayOrder":1,"dayType":"REST","exercises":[],"sourceDayId":40,"preservesTemplateMetadata":true}
                """,com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
        when(workoutPlanRepository.save(any(WorkoutPlan.class))).thenAnswer(i->i.getArgument(0));
        var revised=workoutPlanService.reviseWorkoutPlan(1L,42L,"New",null,LocalDate.of(2026,12,2),java.util.List.of(owned));
        assertEquals("fitcore-beginner-rest",revised.getWorkoutDays().getFirst().getSourceTemplateCode());
        assertEquals(2,revised.getWorkoutDays().getFirst().getSourceTemplateVersion());
    }
}
