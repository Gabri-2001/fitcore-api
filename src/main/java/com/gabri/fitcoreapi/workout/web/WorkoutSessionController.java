package com.gabri.fitcoreapi.workout.web;

import com.gabri.fitcoreapi.workout.domain.WorkoutSession;
import com.gabri.fitcoreapi.workout.dto.CreateWorkoutSessionRequest;
import com.gabri.fitcoreapi.workout.dto.WorkoutSessionResponse;
import com.gabri.fitcoreapi.workout.service.WorkoutSessionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import com.gabri.fitcoreapi.workout.dto.RecordSessionCardioRequest;
import com.gabri.fitcoreapi.workout.dto.RecordCircuitStationRequest;
import com.gabri.fitcoreapi.workout.dto.WorkoutSessionCircuitResponse;
import com.gabri.fitcoreapi.workout.dto.WorkoutSessionCardioBlockResponse;
import com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayCardioBlockRequest;

@Tag(name = "Workout Sessions", description = "Operations related to real workout sessions")
@RestController
@RequestMapping("/api/users/{userId}/workout-sessions")
@PreAuthorize("@userAccess.isCurrentUser(#userId)")
public class WorkoutSessionController {

    private final WorkoutSessionService workoutSessionService;

    public WorkoutSessionController(WorkoutSessionService workoutSessionService) {
        this.workoutSessionService = workoutSessionService;
    }

    @Operation(summary = "Create a real workout session for a user")
    @PostMapping
    public ResponseEntity<WorkoutSessionResponse> createWorkoutSession(
            @Parameter(description = "User id") @PathVariable Long userId,
            @Valid @RequestBody CreateWorkoutSessionRequest request
    ) {
        // Requests from older clients keep the original service entry point.
        // The new type-aware path is used only when the user supplies a choice.
        WorkoutSession workoutSession = request.isSupportsSessionCircuits()
                ? workoutSessionService.createWorkoutSession(
                        userId, request.getWorkoutDayId(), request.getSessionDate(),
                        request.getSessionCategory(), request.getSessionIntensity(),
                        request.getDurationMinutes(), request.getNotes(),
                        request.getEstimatedTotalCaloriesBurned(), request.getTrainingDayType(),
                        request.isTrainingDayTypeManual(),request.isSupportsSessionCardio(),true)
                : request.isSupportsSessionCardio()
                ? workoutSessionService.createWorkoutSession(
                        userId, request.getWorkoutDayId(), request.getSessionDate(),
                        request.getSessionCategory(), request.getSessionIntensity(),
                        request.getDurationMinutes(), request.getNotes(),
                        request.getEstimatedTotalCaloriesBurned(), request.getTrainingDayType(),
                        request.isTrainingDayTypeManual(), true)
                : request.getTrainingDayType() == null
                && !request.isTrainingDayTypeManual()
                ? workoutSessionService.createWorkoutSession(
                        userId, request.getWorkoutDayId(), request.getSessionDate(),
                        request.getSessionCategory(), request.getSessionIntensity(),
                        request.getDurationMinutes(), request.getNotes(),
                        request.getEstimatedTotalCaloriesBurned())
                : workoutSessionService.createWorkoutSession(
                        userId, request.getWorkoutDayId(), request.getSessionDate(),
                        request.getSessionCategory(), request.getSessionIntensity(),
                        request.getDurationMinutes(), request.getNotes(),
                        request.getEstimatedTotalCaloriesBurned(), request.getTrainingDayType(),
                        request.isTrainingDayTypeManual());

        URI location = URI.create("/api/users/" + userId + "/workout-sessions/" + workoutSession.getId());
        return ResponseEntity.created(location).body(WorkoutSessionResponse.from(workoutSession));
    }

    @Operation(summary = "Load the exercises of the linked plan day into an empty, in-progress session")
    @PostMapping("/{workoutSessionId}/import-planned-exercises")
    public WorkoutSessionResponse importPlannedExercises(
            @PathVariable Long userId, @PathVariable Long workoutSessionId,
            @RequestParam(defaultValue = "false") boolean supportsSessionCardio,
            @RequestParam(defaultValue = "false") boolean supportsSessionCircuits
    ) {
        return WorkoutSessionResponse.from(supportsSessionCircuits
                ? workoutSessionService.importPlannedExercises(userId,workoutSessionId,supportsSessionCardio,true)
                : supportsSessionCardio
                ? workoutSessionService.importPlannedExercises(userId, workoutSessionId, true)
                : workoutSessionService.importPlannedExercises(userId, workoutSessionId));
    }

    @GetMapping("/{workoutSessionId}/circuits")
    public List<WorkoutSessionCircuitResponse> listCircuits(@PathVariable Long userId,@PathVariable Long workoutSessionId) {
        return workoutSessionService.listCircuits(userId,workoutSessionId);
    }

    @PutMapping("/{workoutSessionId}/circuits/{circuitId}/rounds/{round}/stations/{station}/result")
    public WorkoutSessionCircuitResponse recordCircuitStation(@PathVariable Long userId,@PathVariable Long workoutSessionId,
            @PathVariable Long circuitId,@PathVariable int round,@PathVariable int station,
            @Valid @RequestBody RecordCircuitStationRequest request) {
        return workoutSessionService.recordCircuitStation(userId,workoutSessionId,circuitId,round,station,request);
    }

    @PutMapping("/{workoutSessionId}/circuits/{circuitId}/rounds/{round}/stations/{station}/skip")
    public WorkoutSessionCircuitResponse skipCircuitStation(@PathVariable Long userId,@PathVariable Long workoutSessionId,
            @PathVariable Long circuitId,@PathVariable int round,@PathVariable int station) {
        return workoutSessionService.skipCircuitStation(userId,workoutSessionId,circuitId,round,station);
    }

    @PutMapping("/{workoutSessionId}/circuits/{circuitId}/skip-remaining")
    public WorkoutSessionCircuitResponse skipRemainingCircuit(@PathVariable Long userId,@PathVariable Long workoutSessionId,
            @PathVariable Long circuitId) {
        return workoutSessionService.skipRemainingCircuit(userId,workoutSessionId,circuitId);
    }

    @GetMapping("/{workoutSessionId}/cardio-blocks")
    public List<WorkoutSessionCardioBlockResponse> listCardio(@PathVariable Long userId,
            @PathVariable Long workoutSessionId) {
        return workoutSessionService.listCardio(userId, workoutSessionId);
    }

    @PostMapping("/{workoutSessionId}/cardio-blocks")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkoutSessionCardioBlockResponse addFreeCardio(@PathVariable Long userId,
            @PathVariable Long workoutSessionId, @Valid @RequestBody CreateWorkoutDayCardioBlockRequest request) {
        return workoutSessionService.addFreeCardio(userId, workoutSessionId, request);
    }

    @PutMapping("/{workoutSessionId}/cardio-blocks/{blockId}/result")
    public WorkoutSessionCardioBlockResponse recordCardio(@PathVariable Long userId,
            @PathVariable Long workoutSessionId, @PathVariable Long blockId,
            @Valid @RequestBody RecordSessionCardioRequest request) {
        return workoutSessionService.recordCardio(userId, workoutSessionId, blockId, request);
    }

    @PutMapping("/{workoutSessionId}/cardio-blocks/{blockId}/skip")
    public WorkoutSessionCardioBlockResponse skipCardio(@PathVariable Long userId,
            @PathVariable Long workoutSessionId, @PathVariable Long blockId) {
        return workoutSessionService.skipCardio(userId, workoutSessionId, blockId);
    }

    @Operation(summary = "Get workout sessions of a user, optionally filtered by date range")
    @GetMapping
    public List<WorkoutSessionResponse> getWorkoutSessions(
            @Parameter(description = "User id") @PathVariable Long userId,
            @Parameter(description = "Start date filter") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @Parameter(description = "End date filter") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        List<WorkoutSession> sessions;

        if (startDate != null && endDate != null) {
            sessions = workoutSessionService.getWorkoutSessionsByUserAndDateRange(userId, startDate, endDate);
        } else {
            sessions = workoutSessionService.getWorkoutSessionsByUser(userId);
        }

        return sessions.stream()
                .map(WorkoutSessionResponse::from)
                .toList();
    }

    @Operation(summary = "Get a workout session by id")
    @GetMapping("/{workoutSessionId}")
    public WorkoutSessionResponse getWorkoutSessionById(
            @Parameter(description = "User id") @PathVariable Long userId,
            @Parameter(description = "Workout session id") @PathVariable Long workoutSessionId
    ) {
        return WorkoutSessionResponse.from(
                workoutSessionService.getWorkoutSessionById(userId, workoutSessionId)
        );
    }

    @Operation(summary = "Update an in-progress workout session")
    @PatchMapping("/{workoutSessionId}")
    public WorkoutSessionResponse updateWorkoutSession(
            @PathVariable Long userId,
            @PathVariable Long workoutSessionId,
            @Valid @RequestBody com.gabri.fitcoreapi.workout.dto.UpdateWorkoutSessionRequest request
    ) {
        return WorkoutSessionResponse.from(workoutSessionService.updateWorkoutSession(
                userId, workoutSessionId, request.sessionDate(), request.sessionCategory(),
                request.sessionIntensity(), request.durationMinutes(), request.notes(),
                request.estimatedTotalCaloriesBurned(), request.trainingDayType(),
                request.trainingDayTypeManual()));
    }

    @Operation(summary = "Complete an in-progress workout session")
    @PostMapping("/{workoutSessionId}/complete")
    public WorkoutSessionResponse completeWorkoutSession(@PathVariable Long userId,
            @PathVariable Long workoutSessionId) {
        return WorkoutSessionResponse.from(workoutSessionService.completeWorkoutSession(userId, workoutSessionId));
    }

    @Operation(summary = "Cancel an in-progress workout session")
    @PostMapping("/{workoutSessionId}/cancel")
    public WorkoutSessionResponse cancelWorkoutSession(@PathVariable Long userId,
            @PathVariable Long workoutSessionId) {
        return WorkoutSessionResponse.from(workoutSessionService.cancelWorkoutSession(userId, workoutSessionId));
    }

    @Operation(summary = "Delete a workout session that has not been completed")
    @DeleteMapping("/{workoutSessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteWorkoutSession(@PathVariable Long userId, @PathVariable Long workoutSessionId) {
        workoutSessionService.deleteWorkoutSession(userId, workoutSessionId);
    }
}
