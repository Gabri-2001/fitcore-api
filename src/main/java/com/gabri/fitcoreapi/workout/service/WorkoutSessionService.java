package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.common.i18n.MessageResolver;
import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.WorkoutDay;
import com.gabri.fitcoreapi.workout.domain.WorkoutExercise;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionExercise;
import com.gabri.fitcoreapi.workout.domain.ExerciseSetLog;
import com.gabri.fitcoreapi.workout.domain.WorkoutSession;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionStatus;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.repository.WorkoutSessionRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;
import java.util.Comparator;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCircuit;
import com.gabri.fitcoreapi.workout.dto.WorkoutSessionCircuitResponse;
import com.gabri.fitcoreapi.workout.dto.RecordCircuitStationRequest;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCardioBlock;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import com.gabri.fitcoreapi.workout.dto.WorkoutSessionCardioBlockResponse;
import com.gabri.fitcoreapi.workout.dto.RecordSessionCardioRequest;
import com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayCardioBlockRequest;

@Service
@Transactional
public class WorkoutSessionService {

    private final WorkoutSessionRepository workoutSessionRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;
    private final MessageResolver messageResolver;

    public WorkoutSessionService(
            WorkoutSessionRepository workoutSessionRepository,
            UserRepository userRepository,
            EntityManager entityManager,
            MessageResolver messageResolver
    ) {
        this.workoutSessionRepository = workoutSessionRepository;
        this.userRepository = userRepository;
        this.entityManager = entityManager;
        this.messageResolver = messageResolver;
    }

    public WorkoutSession createWorkoutSession(Long userId, Long workoutDayId,
            LocalDate sessionDate, WorkoutSessionCategory category,
            WorkoutSessionIntensity intensity, Integer durationMinutes, String notes,
            BigDecimal calories, com.gabri.fitcoreapi.workout.domain.WorkoutDayType dayType,
            boolean dayTypeManual) {
        return createWorkoutSession(userId, workoutDayId, sessionDate, category, intensity,
                durationMinutes, notes, calories, dayType, dayTypeManual, false);
    }

    public WorkoutSession createWorkoutSession(Long userId, Long workoutDayId,
            LocalDate sessionDate, WorkoutSessionCategory category,
            WorkoutSessionIntensity intensity, Integer durationMinutes, String notes,
            BigDecimal calories, WorkoutDayType dayType, boolean dayTypeManual, boolean supportsCardio) {
        return createWorkoutSession(userId,workoutDayId,sessionDate,category,intensity,durationMinutes,
                notes,calories,dayType,dayTypeManual,supportsCardio,false);
    }

    public WorkoutSession createWorkoutSession(Long userId, Long workoutDayId,
            LocalDate sessionDate, WorkoutSessionCategory category,
            WorkoutSessionIntensity intensity, Integer durationMinutes, String notes,
            BigDecimal calories, WorkoutDayType dayType, boolean dayTypeManual,
            boolean supportsCardio, boolean supportsCircuits) {
        WorkoutSession session = createWorkoutSessionInternal(userId, workoutDayId, sessionDate,
                category, intensity, durationMinutes, notes, calories, supportsCardio, supportsCircuits);
        if(dayTypeManual && dayType == null) {
            throw new BusinessRuleException("Selecciona un tipo de entrenamiento manual");
        }
        if(dayType == com.gabri.fitcoreapi.workout.domain.WorkoutDayType.REST) {
            throw new BusinessRuleException("Descanso no puede ser una sesión de entrenamiento");
        }
        if(dayType == null && !dayTypeManual && session.getWorkoutDay() != null) {
            dayType = session.getWorkoutDay().getDayType();
            if(dayType == com.gabri.fitcoreapi.workout.domain.WorkoutDayType.REST) dayType = null;
        }
        session.setTrainingDayClassification(dayType, dayTypeManual);
        return workoutSessionRepository.save(session);
    }

    public WorkoutSession createWorkoutSession(
            Long userId,
            Long workoutDayId,
            LocalDate sessionDate,
            WorkoutSessionCategory sessionCategory,
            WorkoutSessionIntensity sessionIntensity,
            Integer durationMinutes,
            String notes,
            BigDecimal estimatedTotalCaloriesBurned
    ) {
        return createWorkoutSessionInternal(userId, workoutDayId, sessionDate, sessionCategory,
                sessionIntensity, durationMinutes, notes, estimatedTotalCaloriesBurned, false, false);
    }

    private WorkoutSession createWorkoutSessionInternal(Long userId, Long workoutDayId,
            LocalDate sessionDate, WorkoutSessionCategory sessionCategory, WorkoutSessionIntensity sessionIntensity,
            Integer durationMinutes, String notes, BigDecimal estimatedTotalCaloriesBurned, boolean supportsCardio, boolean supportsCircuits) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        messageResolver.get("error.user.notFound", userId)
                ));

        WorkoutSession workoutSession = new WorkoutSession(
                sessionDate,
                sessionCategory,
                sessionIntensity,
                durationMinutes,
                notes,
                estimatedTotalCaloriesBurned
        );

        workoutSession.setUser(user);

        if (workoutDayId != null) {
            WorkoutDay workoutDay = entityManager.find(WorkoutDay.class, workoutDayId);

            if (workoutDay == null) {
                throw new ResourceNotFoundException(
                        messageResolver.get("error.workoutDay.notFound", workoutDayId)
                );
            }

            if (!workoutDay.getWorkoutPlan().getUser().getId().equals(user.getId())) {
                throw new ResourceNotFoundException(messageResolver.get("error.workoutDay.notFound", workoutDayId));
            }

            workoutSession.setWorkoutDay(workoutDay);
            populateFromWorkoutDay(workoutSession, workoutDay, supportsCardio, supportsCircuits);
        }

        return workoutSessionRepository.save(workoutSession);
    }

    /**
     * Each workout session keeps its own snapshot of the chosen plan day.
     * Changing a plan later must never rewrite the sets or exercise list
     * belonging to an existing session.
     */
    private void populateFromWorkoutDay(WorkoutSession session, WorkoutDay workoutDay, boolean supportsCardio, boolean supportsCircuits) {
        if (!supportsCircuits && !workoutDay.getCircuits().isEmpty())
            throw new BusinessRuleException("El cliente debe admitir el registro de circuitos de la sesión");
        if (!supportsCardio && !workoutDay.getCardioBlocks().isEmpty())
            throw new BusinessRuleException("El cliente debe admitir el registro cardiovascular de la sesión");
        if (supportsCardio) workoutDay.getCardioBlocks().forEach(session::addCardioBlock);
        workoutDay.getWorkoutExercises().stream()
                .sorted(Comparator.comparing(WorkoutExercise::getExerciseOrder))
                .forEach(planned -> {
                    if (workoutDay.isCircuitStation(planned.getExerciseOrder())) {
                        workoutDay.getCircuits().stream()
                                .filter(c -> c.getFirstExerciseOrder()==planned.getExerciseOrder())
                                .findFirst().ifPresent(session::addCircuit);
                        return;
                    }
                    WorkoutSessionExercise sessionExercise = new WorkoutSessionExercise(
                            planned, planned.getExerciseVariant(), planned.getRestSeconds(),
                            false, 0, 0, null, null, null, null
                    );
                    // Extended targets remain recommendations, never measured results.
                    // Preserve historical prefill for legacy fixed-target plans.
                    boolean extended = supportsCardio || supportsCircuits || planned.hasExtendedTargets();
                    for (int number = 1; number <= planned.getSets(); number++) {
                        ExerciseSetLog set = new ExerciseSetLog(
                                sessionExercise, number, null, extended ? null : planned.getReps(),
                                null, null, false, null
                        );
                        String loadMode = "BODYWEIGHT".equals(
                                planned.getExerciseVariant().getResistanceSource())
                                ? "BODYWEIGHT" : "EXTERNAL_LOAD";
                        set.updateMetrics(extended ? null : planned.getTargetDurationSeconds(),
                                extended ? null : planned.getTargetDistanceMeters(), null, null, loadMode);
                        sessionExercise.addSetLog(set);
                    }
                    session.addSessionExercise(sessionExercise);
                });
    }

    /**
     * Explicit recovery for sessions started before automatic plan import.
     * Never overwrites an exercise the user has already recorded.
     */
    public WorkoutSession importPlannedExercises(Long userId, Long sessionId) {
        return importPlannedExercises(userId, sessionId, false);
    }

    public WorkoutSession importPlannedExercises(Long userId, Long sessionId, boolean supportsCardio) {
        return importPlannedExercises(userId,sessionId,supportsCardio,false);
    }

    public WorkoutSession importPlannedExercises(Long userId, Long sessionId, boolean supportsCardio, boolean supportsCircuits) {
        WorkoutSession session = ownedForUpdate(userId, sessionId);
        if (!session.isEditable()) {
            throw new BusinessRuleException("Solo se pueden cargar ejercicios en sesiones en curso");
        }
        if (session.getWorkoutDay() == null) {
            throw new BusinessRuleException("Esta sesión no tiene un día del plan asociado");
        }
        if (!session.getSessionExercises().isEmpty() || !session.getCardioBlocks().isEmpty() || !session.getCircuits().isEmpty()) {
            throw new BusinessRuleException(
                    "La sesión ya contiene ejercicios. No se importarán duplicados");
        }
        if (session.getWorkoutDay().getWorkoutExercises().isEmpty() && session.getWorkoutDay().getCardioBlocks().isEmpty()) {
            throw new BusinessRuleException("El día del plan seleccionado no contiene ejercicios");
        }
        populateFromWorkoutDay(session, session.getWorkoutDay(), supportsCardio, supportsCircuits);
        return workoutSessionRepository.save(session);
    }

    @Transactional(readOnly = true)
    public List<WorkoutSession> getWorkoutSessionsByUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        messageResolver.get("error.user.notFound", userId)
                ));

        return workoutSessionRepository.findByUserOrderBySessionDateDesc(user);
    }

    @Transactional(readOnly = true)
    public List<WorkoutSession> getWorkoutSessionsByUserAndDateRange(
            Long userId,
            LocalDate startDate,
            LocalDate endDate
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        messageResolver.get("error.user.notFound", userId)
                ));

        return workoutSessionRepository.findByUserAndSessionDateBetweenOrderBySessionDateDesc(
                user, startDate, endDate
        );
    }

    @Transactional(readOnly = true)
    public WorkoutSession getWorkoutSessionById(Long userId, Long workoutSessionId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        messageResolver.get("error.user.notFound", userId)
                ));

        return workoutSessionRepository.findByIdAndUser(workoutSessionId, user)
                .orElseThrow(() -> new ResourceNotFoundException(
                        messageResolver.get("error.workoutSession.notFound", workoutSessionId)
                ));
    }

    public WorkoutSession updateWorkoutSession(Long userId, Long workoutSessionId,
            LocalDate sessionDate, WorkoutSessionCategory category, WorkoutSessionIntensity intensity,
            Integer durationMinutes, String notes, BigDecimal estimatedCalories,
            com.gabri.fitcoreapi.workout.domain.WorkoutDayType trainingType,
            Boolean manualType) {
        WorkoutSession session = updateWorkoutSession(userId, workoutSessionId,
                sessionDate, category, intensity, durationMinutes, notes, estimatedCalories);
        if(trainingType != null || manualType != null) {
            boolean manual = manualType != null ? manualType : session.isTrainingDayTypeManual();
            // Explicitly changing to automatic without a type clears any previous
            // manual label until the current exercises support a new classification.
            var type = Boolean.FALSE.equals(manualType) ? trainingType :
                    trainingType != null ? trainingType : session.getTrainingDayType();
            if(type == com.gabri.fitcoreapi.workout.domain.WorkoutDayType.REST) {
                throw new BusinessRuleException("Descanso no puede ser una sesión de entrenamiento");
            }
            if(manual && type == null) {
                throw new BusinessRuleException("Selecciona un tipo de entrenamiento manual");
            }
            session.setTrainingDayClassification(type, manual);
        }
        return session;
    }

    public WorkoutSession updateWorkoutSession(Long userId, Long workoutSessionId,
            LocalDate sessionDate, WorkoutSessionCategory category, WorkoutSessionIntensity intensity,
            Integer durationMinutes, String notes, BigDecimal estimatedCalories) {
        WorkoutSession session = ownedForUpdate(userId, workoutSessionId);
        try {
            session.update(sessionDate, category, intensity, durationMinutes, notes, estimatedCalories);
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        return session;
    }

    public WorkoutSession completeWorkoutSession(Long userId, Long workoutSessionId) {
        WorkoutSession session = ownedForUpdate(userId, workoutSessionId);
        try {
            session.complete(Instant.now());
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        return session;
    }

    public WorkoutSession cancelWorkoutSession(Long userId, Long workoutSessionId) {
        WorkoutSession session = ownedForUpdate(userId, workoutSessionId);
        try {
            session.cancel();
        } catch (IllegalStateException exception) {
            throw new BusinessRuleException(exception.getMessage());
        }
        return session;
    }

    private WorkoutSession ownedForUpdate(Long userId, Long sessionId) {
        return workoutSessionRepository.findOwnedForUpdate(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        messageResolver.get("error.workoutSession.notFound", sessionId)));
    }

    @Transactional(readOnly = true)
    public List<WorkoutSessionCardioBlockResponse> listCardio(Long userId, Long sessionId) {
        return getWorkoutSessionById(userId, sessionId).getCardioBlocks().stream()
                .map(WorkoutSessionCardioBlockResponse::from).toList();
    }

    private WorkoutSessionCardioBlock ownedCardioForUpdate(Long userId, Long sessionId, Long blockId) {
        return ownedForUpdate(userId, sessionId).getCardioBlocks().stream()
                .filter(b -> blockId.equals(b.getId())).findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Cardio block not found"));
    }

    public WorkoutSessionCardioBlockResponse recordCardio(Long userId, Long sessionId, Long blockId,
            RecordSessionCardioRequest request) {
        var block = ownedCardioForUpdate(userId, sessionId, blockId);
        if (request.actualElapsedSeconds() == null)
            throw new BusinessRuleException("Actual elapsed seconds are required");
        try {
            block.recordResult(request.actualStartedAt(), request.actualElapsedSeconds(), request.actualMovingSeconds(),
                    request.actualDistanceMeters(), request.averageHeartRate(), request.perceivedIntensity(), request.notes());
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new BusinessRuleException(ex.getMessage());
        }
        return WorkoutSessionCardioBlockResponse.from(block);
    }

    public WorkoutSessionCardioBlockResponse skipCardio(Long userId, Long sessionId, Long blockId) {
        var block = ownedCardioForUpdate(userId, sessionId, blockId);
        try {
            block.skip();
        } catch (IllegalStateException ex) {
            throw new BusinessRuleException(ex.getMessage());
        }
        return WorkoutSessionCardioBlockResponse.from(block);
    }

    public WorkoutSessionCardioBlockResponse addFreeCardio(Long userId, Long sessionId,
            CreateWorkoutDayCardioBlockRequest request) {
        var session = ownedForUpdate(userId, sessionId);
        if (session.getWorkoutDay() != null)
            throw new BusinessRuleException("This operation is for free sessions only");
        try {
            var block = session.addCardioBlock(request.toDomain());
            entityManager.persist(block);
            entityManager.flush();
            return WorkoutSessionCardioBlockResponse.from(block);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new BusinessRuleException(ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<WorkoutSessionCircuitResponse> listCircuits(Long userId, Long sessionId) {
        return getWorkoutSessionById(userId,sessionId).getCircuits().stream()
                .map(WorkoutSessionCircuitResponse::from).toList();
    }

    private WorkoutSessionCircuit ownedCircuitForUpdate(Long userId, Long sessionId, Long circuitId) {
        var session=ownedForUpdate(userId,sessionId);
        var circuit=session.getCircuits().stream().filter(c->circuitId.equals(c.getId())).findFirst()
                .orElseThrow(()->new ResourceNotFoundException("Circuit not found"));
        if(!session.isEditable())throw new BusinessRuleException("Only an in-progress workout session can be modified");
        return circuit;
    }

    private WorkoutSessionCircuit.StationRound circuitStep(WorkoutSessionCircuit circuit, int round, int station) {
        return circuit.sequence().stream().filter(s->s.round()==round && s.station()==station).findFirst()
                .orElseThrow(()->new ResourceNotFoundException("Circuit station round not found"));
    }

    private void requireNextCircuitStep(WorkoutSessionCircuit circuit, WorkoutSessionCircuit.StationRound step) {
        var next=circuit.progress().next();
        if(next==null || next.round()!=step.round() || next.station()!=step.station())
            throw new BusinessRuleException("Resolve the current circuit station first");
    }

    public WorkoutSessionCircuitResponse recordCircuitStation(Long userId,Long sessionId,Long circuitId,
            int round,int station,RecordCircuitStationRequest request) {
        var circuit=ownedCircuitForUpdate(userId,sessionId,circuitId);
        var step=circuitStep(circuit,round,station);
        var log=step.log();
        if(log.isCircuitSkipped())throw new BusinessRuleException("Skipped stations cannot be overwritten");
        if(!log.isCompleted())requireNextCircuitStep(circuit,step);
        var exercise=log.getWorkoutSessionExercise();
        String mode=request.loadMode()==null?log.getLoadMode():request.loadMode();
        if("BODYWEIGHT".equals(exercise.getExerciseVariant().getResistanceSource()) && "EXTERNAL_LOAD".equals(mode))
            throw new BusinessRuleException("Use a supported bodyweight load mode");
        ExerciseSetLogService.validateMetrics(exercise,request.weight(),request.reps(),request.rir(),true,
                request.durationSeconds(),request.distanceMeters(),request.addedWeightKg(),request.assistanceWeightKg(),mode);
        log.update(round,request.weight(),request.reps(),request.rir(),request.rpe(),true,request.notes());
        log.updateMetrics(request.durationSeconds(),request.distanceMeters(),request.addedWeightKg(),request.assistanceWeightKg(),mode);
        log.markCircuitResult(Instant.now());
        exercise.synchronizeSetSummary();
        return WorkoutSessionCircuitResponse.from(circuit);
    }

    public WorkoutSessionCircuitResponse skipCircuitStation(Long userId,Long sessionId,Long circuitId,int round,int station) {
        var circuit=ownedCircuitForUpdate(userId,sessionId,circuitId);
        var step=circuitStep(circuit,round,station);
        if(step.log().isCompleted())throw new BusinessRuleException("Performed stations cannot be skipped");
        if(!step.log().isCircuitSkipped()) {
            requireNextCircuitStep(circuit,step);
            step.log().skipCircuitStation(Instant.now());
            step.log().getWorkoutSessionExercise().synchronizeSetSummary();
        }
        return WorkoutSessionCircuitResponse.from(circuit);
    }

    /** Explicitly finish an incomplete circuit without inventing performed sets. */
    public WorkoutSessionCircuitResponse skipRemainingCircuit(Long userId,Long sessionId,Long circuitId) {
        var circuit=ownedCircuitForUpdate(userId,sessionId,circuitId);
        var now=Instant.now();
        for(var step:circuit.sequence()) {
            if(!step.log().isCircuitResolved())step.log().skipCircuitStation(now);
        }
        circuit.getStations().forEach(WorkoutSessionExercise::synchronizeSetSummary);
        return WorkoutSessionCircuitResponse.from(circuit);
    }

    public void deleteWorkoutSession(Long userId, Long workoutSessionId) {
        WorkoutSession session = ownedForUpdate(userId, workoutSessionId);
        if (session.getStatus() == WorkoutSessionStatus.COMPLETED) {
            throw new BusinessRuleException("Completed workout sessions cannot be deleted; cancel or retain the history");
        }
        workoutSessionRepository.delete(session);
    }
}
