package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.exercise.repository.ExerciseVariantRepository;
import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest;
import com.gabri.fitcoreapi.workout.dto.WorkoutDayResponse;
import com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse;
import com.gabri.fitcoreapi.workout.repository.WorkoutDayRepository;
import com.gabri.fitcoreapi.workout.repository.WorkoutExerciseRepository;
import com.gabri.fitcoreapi.workout.repository.WorkoutPlanRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.HashSet;
import java.util.UUID;

@Service
@Transactional
public class WorkoutPlanService {

    private final WorkoutPlanRepository workoutPlanRepository;
    private final UserRepository userRepository;
    private final ExerciseVariantRepository exerciseVariantRepository;
    private final WorkoutDayRepository workoutDayRepository;
    private final WorkoutExerciseRepository workoutExerciseRepository;
    private final TemplatePlanGenerationService templateGenerator;

    public WorkoutPlanService(WorkoutPlanRepository workoutPlanRepository, UserRepository userRepository,
            ExerciseVariantRepository exerciseVariantRepository, WorkoutDayRepository workoutDayRepository,
            WorkoutExerciseRepository workoutExerciseRepository, TemplatePlanGenerationService templateGenerator) {
        this.workoutPlanRepository = workoutPlanRepository;
        this.userRepository = userRepository;
        this.exerciseVariantRepository = exerciseVariantRepository;
        this.workoutDayRepository = workoutDayRepository;
        this.workoutExerciseRepository = workoutExerciseRepository;
        this.templateGenerator=templateGenerator;
    }

    public WorkoutPlan createWorkoutPlan(
            Long userId,
            String name,
            String description,
            LocalDate startDate
    ) {
        return createWorkoutPlan(userId, name, description, startDate, List.of());
    }

    public WorkoutPlan createWorkoutPlan(
            Long userId,
            String name,
            String description,
            LocalDate startDate,
            List<CreateWorkoutDayRequest> dayRequests
    ) {
        User user = lockUser(userId);

        WorkoutPlan previousActivePlan = workoutPlanRepository.findByUserAndActiveTrue(user).orElse(null);

        if(previousActivePlan!=null && previousActivePlan.isWeeklyScheduled())
            throw new BusinessRuleException("Utiliza un editor compatible con la planificación semanal para sustituir este plan");
        if(previousActivePlan!=null && dayRequests!=null && dayRequests.stream().anyMatch(d->d!=null&&d.getTemplateImport()!=null))
            throw new BusinessRuleException("Ya existe un plan activo. Recarga el plan y crea una revisión explícita.");
        if (previousActivePlan != null) requireExplicitCircuits(previousActivePlan, dayRequests);

        UUID planGroupId = previousActivePlan == null
                ? UUID.randomUUID()
                : previousActivePlan.getPlanGroupId();

        int nextVersion = previousActivePlan == null
                ? 1
                : previousActivePlan.getVersion() + 1;

        WorkoutPlan newPlan = new WorkoutPlan(
                planGroupId,
                name,
                description,
                nextVersion,
                true,
                startDate,
                null
        );

        newPlan.setUser(user);

        requireTemplateMetadata(previousActivePlan,dayRequests);
        addStructure(newPlan, dayRequests == null ? List.of() : dayRequests,previousActivePlan);
        if (previousActivePlan != null) {
            previousActivePlan.deactivate(endDateBefore(startDate, previousActivePlan.getStartDate()));
            newPlan.setPreviousPlan(previousActivePlan);
        }

        return workoutPlanRepository.save(newPlan);
    }

    @Transactional(readOnly = true)
    public WorkoutPlan getActiveWorkoutPlan(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        return workoutPlanRepository.findByUserAndActiveTrue(user)
                .orElseThrow(() -> new ResourceNotFoundException("Active workout plan not found for user id: " + userId));
    }

    @Transactional(readOnly = true)
    public List<WorkoutPlan> getWorkoutPlanHistory(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        return workoutPlanRepository.findByUserOrderByStartDateDesc(user);
    }

    @Transactional(readOnly = true)
    public WorkoutPlan getWorkoutPlanById(Long userId, Long workoutPlanId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        return workoutPlanRepository.findByIdAndUser(workoutPlanId, user)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Workout plan not found with id: " + workoutPlanId + " for user id: " + userId
                ));
    }

    @Transactional(readOnly = true)
    public WorkoutPlanDetailResponse getWorkoutPlanDetail(Long userId, Long workoutPlanId) {
        return WorkoutPlanDetailResponse.from(getWorkoutPlanById(userId, workoutPlanId));
    }

    public WorkoutDayResponse reorderExercises(Long userId, Long workoutPlanId, Long workoutDayId,
            List<Long> orderedExerciseIds) {
        WorkoutPlan plan = lockedOwnedPlan(userId,workoutPlanId);
        if (!plan.isActive()) {
            throw new BusinessRuleException("Only an active workout plan can be reordered");
        }

        WorkoutDay day = workoutDayRepository.findByIdAndWorkoutPlanIdAndWorkoutPlanUserId(
                        workoutDayId, workoutPlanId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Workout day not found with id: " + workoutDayId));
        if (!day.getCircuits().isEmpty())
            throw new BusinessRuleException("Los circuitos requieren un editor compatible");
        if (!day.getCardioBlocks().isEmpty())
            throw new BusinessRuleException("Utiliza una revisión con orden completo de ejercicios y cardio");
        List<WorkoutExercise> current = workoutExerciseRepository.findByWorkoutDayOrderByExerciseOrder(day);

        if (orderedExerciseIds == null || orderedExerciseIds.size() != current.size()
                || new HashSet<>(orderedExerciseIds).size() != current.size()
                || !new HashSet<>(orderedExerciseIds).equals(current.stream()
                        .map(WorkoutExercise::getId).collect(java.util.stream.Collectors.toSet()))) {
            throw new BusinessRuleException("The order must contain every workout exercise exactly once");
        }

        var byId = current.stream().collect(java.util.stream.Collectors.toMap(WorkoutExercise::getId, value -> value));
        for (int index = 0; index < orderedExerciseIds.size(); index++) {
            byId.get(orderedExerciseIds.get(index)).changeOrder(index + 1);
        }
        workoutExerciseRepository.saveAll(current);
        day.getWorkoutExercises().sort(java.util.Comparator.comparing(WorkoutExercise::getExerciseOrder));
        return WorkoutDayResponse.from(day);
    }

    public WorkoutPlan reviseWorkoutPlan(Long userId, Long workoutPlanId, String name,
            String description, LocalDate effectiveDate, List<CreateWorkoutDayRequest> dayRequests) {
        return revise(userId,workoutPlanId,name,description,effectiveDate,dayRequests,false);
    }

    /** Explicit schedule-aware revision; the repeating cycle anchor and historical origin remain fixed. */
    public WorkoutPlan reviseWeeklyWorkoutPlan(Long userId,Long workoutPlanId,String name,String description,
            LocalDate effectiveDate,List<CreateWorkoutDayRequest> dayRequests){
        return revise(userId,workoutPlanId,name,description,effectiveDate,dayRequests,true);
    }

    private WorkoutPlan revise(Long userId,Long workoutPlanId,String name,String description,
            LocalDate effectiveDate,List<CreateWorkoutDayRequest> dayRequests,boolean weekly){
        WorkoutPlan current = lockedOwnedPlan(userId,workoutPlanId);
        if (!current.isActive()) {
            throw new BusinessRuleException("Only the active workout plan can be revised");
        }
        if (effectiveDate.isBefore(current.getStartDate())) {
            throw new BusinessRuleException("The revised plan cannot start before the current plan");
        }

        if(current.isWeeklyScheduled()!=weekly)
            throw new BusinessRuleException("La revisión requiere un editor compatible con el calendario del plan");
        if(weekly && (effectiveDate.isAfter(LocalDate.now(java.time.ZoneOffset.UTC)) || dayRequests==null || dayRequests.isEmpty()
                ||dayRequests.size()>7||dayRequests.stream().anyMatch(d->d==null||!d.hasExplicitCircuits()||!d.hasExplicitCardioBlocks()||!d.preservesTemplateMetadata())))
            throw new BusinessRuleException("La revisión semanal requiere fecha válida y todas las posiciones, cardio, circuitos y metadatos");
        requireExplicitCircuits(current, dayRequests);
        // Old editors only serialize exercises and would silently remove cardio.
        if (current.getWorkoutDays().stream().anyMatch(day -> !day.getCardioBlocks().isEmpty()) &&
                (dayRequests == null || dayRequests.isEmpty() ||
                 dayRequests.stream().anyMatch(day -> !day.hasExplicitCardioBlocks())))
            throw new BusinessRuleException("Actualiza el editor para revisar un plan con bloques de cardio");
        WorkoutPlan revised = new WorkoutPlan(current.getPlanGroupId(), name, description,
                current.getVersion() + 1, true, effectiveDate, null);
        revised.setUser(current.getUser());
        revised.setPreviousPlan(current);
        if(weekly)revised.recordWeeklyOrigin(current.getSourceWeekTemplateCode(),current.getSourceWeekTemplateVersion(),current.getCycleAnchorDate());
        requireTemplateMetadata(current,dayRequests);
        addStructure(revised, dayRequests == null ? List.of() : dayRequests,current);
        current.deactivate(endDateBefore(effectiveDate, current.getStartDate()));
        if(weekly)workoutPlanRepository.flush();
        return workoutPlanRepository.save(revised);
    }

    public WorkoutPlan duplicateWorkoutPlan(Long userId, Long workoutPlanId, String name, LocalDate startDate) {
        WorkoutPlan source = lockedOwnedPlan(userId,workoutPlanId);
        WorkoutPlan active = workoutPlanRepository.findByUserAndActiveTrue(source.getUser()).orElse(null);
        if (active != null) {
            active.deactivate(endDateBefore(startDate, active.getStartDate()));
        }

        WorkoutPlan duplicate = new WorkoutPlan(UUID.randomUUID(), name, source.getDescription(),
                1, true, startDate, null);
        duplicate.setUser(source.getUser());
        // Until schedule-aware revision/import is exposed, preserve positions on explicit duplication.
        // Shift the cycle anchor by the same offset as the start date.
        if(source.isWeeklyScheduled())
            duplicate.recordWeeklyOrigin(source.getSourceWeekTemplateCode(),source.getSourceWeekTemplateVersion(),
                    source.getCycleAnchorDate().plusDays(java.time.temporal.ChronoUnit.DAYS.between(source.getStartDate(),startDate)));
        copyStructure(source, duplicate);
        return workoutPlanRepository.save(duplicate);
    }

    private User lockUser(Long userId){
        return userRepository.findForTemplatePlanUpdate(userId)
                .orElseThrow(()->new ResourceNotFoundException("User not found with id: "+userId));
    }

    private WorkoutPlan lockedOwnedPlan(Long userId,Long planId){
        var user=lockUser(userId);
        return workoutPlanRepository.findByIdAndUser(planId,user)
                .orElseThrow(()->new ResourceNotFoundException("Workout plan not found for user"));
    }

    private void requireExplicitCircuits(WorkoutPlan plan, List<CreateWorkoutDayRequest> days) {
        if (plan.getWorkoutDays().stream().anyMatch(day -> !day.getCircuits().isEmpty()) &&
                (days == null || days.isEmpty() || days.stream().anyMatch(day -> day == null || !day.hasExplicitCircuits())))
            throw new BusinessRuleException("Actualiza el editor para revisar un plan con circuitos");
    }

    private LocalDate endDateBefore(LocalDate newStartDate, LocalDate oldStartDate) {
        return newStartDate.isAfter(oldStartDate) ? newStartDate.minusDays(1) : oldStartDate;
    }

    private void copyStructure(WorkoutPlan source, WorkoutPlan target) {
        source.getWorkoutDays().stream()
                .sorted(java.util.Comparator.comparing(WorkoutDay::getDayOrder))
                .forEach(sourceDay -> {
                    WorkoutDay day = new WorkoutDay(sourceDay.getName(), sourceDay.getDayOrder(), sourceDay.getDayType());
                    day.setDayTypeManual(sourceDay.isDayTypeManual());
                    day.copyTemplateOrigin(sourceDay);
                    if(sourceDay.getWeekPosition()!=null)day.assignWeekPosition(sourceDay.getWeekPosition());
                    sourceDay.getWorkoutExercises().stream()
                            .sorted(java.util.Comparator.comparing(WorkoutExercise::getExerciseOrder))
                            .forEach(sourceExercise -> day.addWorkoutExercise(sourceExercise.copyPrescription()));
                    sourceDay.getCardioBlocks().forEach(block -> day.addCardioBlock(block.copyPrescription()));
                    sourceDay.getCircuits().forEach(c -> day.addCircuit(c.getName(),c.getFirstExerciseOrder(),
                            c.getLastExerciseOrder(),c.getRounds(),c.getTransitionRestSeconds(),c.getRoundRestSeconds(),c.getInstructions()));
                    target.addWorkoutDay(day);
                });
    }

    private void requireTemplateMetadata(WorkoutPlan source,List<CreateWorkoutDayRequest> days){
        if(source==null)return;
        boolean hasMetadata=source.getWorkoutDays().stream().anyMatch(d->d.getSourceTemplateCode()!=null
                ||d.getWorkoutExercises().stream().anyMatch(e->e.getExecutionInstructions()!=null||e.getRequirementNotes()!=null));
        if(hasMetadata&&(days==null||days.isEmpty()||days.stream().anyMatch(d->d==null||!d.preservesTemplateMetadata())))
            throw new BusinessRuleException("Actualiza el editor para conservar la procedencia e instrucciones de las plantillas");
    }

    private void addStructure(WorkoutPlan plan, List<CreateWorkoutDayRequest> dayRequests,WorkoutPlan source) {
        var dayOrders = new HashSet<Integer>();
        var weekPositions = new HashSet<Integer>();
        for (CreateWorkoutDayRequest dayRequest : dayRequests) {
            Integer position=dayRequest.getWeekPosition();
            if(plan.isWeeklyScheduled()){
                if(position==null||position<1||position>7||!weekPositions.add(position)||dayRequest.getDayType()==WorkoutDayType.REST
                        ||dayRequest.getExercises().isEmpty()&&dayRequest.getCardioBlocks().isEmpty())
                    throw new BusinessRuleException("Cada sesión semanal debe tener actividad y una posición única del 1 al 7");
            }else if(position!=null)throw new BusinessRuleException("El plan no tiene calendario semanal");
            if (!dayOrders.add(dayRequest.getDayOrder())) {
                throw new BusinessRuleException("Workout day order must be unique within a plan");
            }
            WorkoutDay day = new WorkoutDay(dayRequest.getName(), dayRequest.getDayOrder(), dayRequest.getDayType());
            day.setDayTypeManual(dayRequest.isDayTypeManual());
            if(dayRequest.getSourceDayId()!=null){
                if(source==null)throw new BusinessRuleException("El día de origen no pertenece al plan actual");
                var original=source.getWorkoutDays().stream().filter(d->dayRequest.getSourceDayId().equals(d.getId()))
                        .findFirst().orElseThrow(()->new BusinessRuleException("El día de origen no pertenece al plan actual"));
                day.copyTemplateOrigin(original);
            }
            WorkoutDay canonical=null;
            var imported=dayRequest.getTemplateImport();
            if(imported!=null){
                if(dayRequest.getSourceDayId()!=null)
                    throw new BusinessRuleException("No se puede combinar un día guardado y una plantilla nueva");
                if(!dayRequest.preservesTemplateMetadata())
                    throw new BusinessRuleException("El editor debe conservar los metadatos de la plantilla");
                var selection=imported.toSelection();
                var generated=templateGenerator.materializeDay(selection,dayRequest.getDayOrder());
                long selectedCount=generated.report().resolution().steps().stream().filter(step->step.selected()!=null).count();
                if(selection.preferences().size()!=selectedCount)
                    throw new BusinessRuleException("Confirma todas las opciones de la plantilla antes de guardar");
                canonical=generated.day();
                day.copyTemplateOrigin(canonical);
            }
            var exerciseOrders = new HashSet<Integer>();
            for (var exerciseRequest : dayRequest.getExercises()) {
                if (!exerciseOrders.add(exerciseRequest.getExerciseOrder())) {
                    throw new BusinessRuleException("Exercise order must be unique within a workout day");
                }
                var variant = exerciseVariantRepository.findByCodeAndActiveTrue(exerciseRequest.getExerciseVariantCode())
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Exercise variant not found with code: " + exerciseRequest.getExerciseVariantCode()));
                String unit = variant.getExercise().getDefaultUnit();
                if ("SECONDS".equals(unit)) {
                    if (exerciseRequest.getTargetDurationSeconds() == null ||
                            exerciseRequest.getTargetDurationSeconds() < 1 ||
                            exerciseRequest.getReps() != null) {
                        throw new BusinessRuleException("El ejercicio por tiempo requiere segundos y no repeticiones");
                    }
                } else if (exerciseRequest.getReps() == null || exerciseRequest.getReps() < 1) {
                    throw new BusinessRuleException("El ejercicio requiere repeticiones");
                }
                var exercise = new WorkoutExercise(
                        variant, exerciseRequest.getSets(), exerciseRequest.getReps(),
                        exerciseRequest.getRestSeconds(), exerciseRequest.getExerciseOrder(),
                        exerciseRequest.getTargetDurationSeconds(), exerciseRequest.getTargetDistanceMeters());
                try {
                    exercise.configureTargetExtensions(exerciseRequest.getRepsMax(),
                            exerciseRequest.getTargetDurationMaxSeconds(),
                            exerciseRequest.getTargetRirMin(), exerciseRequest.getTargetRirMax());
                    exercise.configureCountingMode(exerciseRequest.getCountingMode());
                    exercise.configureExecutionCues(exerciseRequest.getExecutionInstructions(),exerciseRequest.getRequirementNotes());
                } catch (IllegalArgumentException ex) {
                    throw new BusinessRuleException(ex.getMessage());
                }
                day.addWorkoutExercise(exercise);
            }
            for (var cardio : dayRequest.getCardioBlocks()) {
                try {
                    if (cardio == null) throw new IllegalArgumentException("Bloque cardiovascular vacío");
                    var block = cardio.toDomain();
                    if (!exerciseOrders.add(block.getBlockOrder()))
                        throw new IllegalArgumentException("La posición del cardio coincide con otra actividad");
                    day.addCardioBlock(block);
                } catch (IllegalArgumentException ex) {
                    throw new BusinessRuleException(ex.getMessage());
                }
            }
            for (var circuit : dayRequest.getCircuits()) {
                try {
                    if (circuit == null) throw new IllegalArgumentException("Circuito vacío");
                    circuit.addTo(day);
                } catch (IllegalArgumentException ex) {
                    throw new BusinessRuleException(ex.getMessage());
                }
            }
            if (!day.getCardioBlocks().isEmpty() || !day.getCircuits().isEmpty()) {
                for (int activityPosition = 1; activityPosition <= exerciseOrders.size(); activityPosition++)
                    if (!exerciseOrders.contains(activityPosition))
                        throw new BusinessRuleException("El orden conjunto de actividades debe ser consecutivo");
            }
            if(imported!=null && !imported.customized()){
                if(!WorkoutDayResponse.from(canonical).equals(WorkoutDayResponse.from(day)))
                    throw new BusinessRuleException("La plantilla cambió o el borrador no coincide con la selección confirmada. Revisa el día antes de guardar.");
                if(position!=null)canonical.assignWeekPosition(position);
                plan.addWorkoutDay(canonical);
            }else{
                // Explicit custom edits use the ordinary plan constraints, not a claim of equipment suitability.
                if(position!=null)day.assignWeekPosition(position);
                plan.addWorkoutDay(day);
            }
        }
    }
}
