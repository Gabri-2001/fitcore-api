package com.gabri.fitcoreapi.workout.web;

import com.gabri.fitcoreapi.workout.domain.WorkoutPlan;
import com.gabri.fitcoreapi.workout.dto.CreateWorkoutPlanRequest;
import com.gabri.fitcoreapi.workout.dto.WorkoutPlanResponse;
import com.gabri.fitcoreapi.workout.service.WorkoutPlanService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.net.URI;
import java.util.List;

@Tag(name = "Workout Plans", description = "Operations related to workout planning")
@RestController
@RequestMapping("/api/users/{userId}/workout-plans")
@PreAuthorize("@userAccess.isCurrentUser(#userId)")
public class WorkoutPlanController {

    private final WorkoutPlanService workoutPlanService;

    public WorkoutPlanController(WorkoutPlanService workoutPlanService) {
        this.workoutPlanService = workoutPlanService;
    }

    @Operation(summary = "Create a new workout plan for a user")
    @PostMapping
    public ResponseEntity<WorkoutPlanResponse> createWorkoutPlan(
            @Parameter(description = "User id") @PathVariable Long userId,
            @Valid @RequestBody CreateWorkoutPlanRequest request
    ) {
        WorkoutPlan workoutPlan = workoutPlanService.createWorkoutPlan(
                userId,
                request.getName(),
                request.getDescription(),
                request.getStartDate(),
                request.getDays()
        );

        URI location = URI.create("/api/users/" + userId + "/workout-plans/" + workoutPlan.getId());
        return ResponseEntity.created(location).body(WorkoutPlanResponse.from(workoutPlan));
    }

    @Operation(summary = "Get a workout plan with its ordered days and exercises")
    @GetMapping("/{workoutPlanId}/detail")
    public com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse getWorkoutPlanDetail(
            @PathVariable Long userId, @PathVariable Long workoutPlanId) {
        return workoutPlanService.getWorkoutPlanDetail(userId, workoutPlanId);
    }

    @Operation(summary = "Reorder all exercises of an active workout day")
    @PutMapping("/{workoutPlanId}/days/{workoutDayId}/exercise-order")
    public com.gabri.fitcoreapi.workout.dto.WorkoutDayResponse reorderExercises(
            @PathVariable Long userId,
            @PathVariable Long workoutPlanId,
            @PathVariable Long workoutDayId,
            @Valid @RequestBody com.gabri.fitcoreapi.workout.dto.ReorderWorkoutExercisesRequest request
    ) {
        return workoutPlanService.reorderExercises(
                userId, workoutPlanId, workoutDayId, request.workoutExerciseIds());
    }

    @Operation(summary = "Create a new version replacing the complete active workout-plan structure")
    @PutMapping("/{workoutPlanId}")
    public ResponseEntity<com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse> reviseWorkoutPlan(
            @PathVariable Long userId,
            @PathVariable Long workoutPlanId,
            @Valid @RequestBody com.gabri.fitcoreapi.workout.dto.ReviseWorkoutPlanRequest request
    ) {
        WorkoutPlan revised = workoutPlanService.reviseWorkoutPlan(userId, workoutPlanId,
                request.name(), request.description(), request.effectiveDate(), request.days());
        return ResponseEntity.created(URI.create("/api/users/" + userId + "/workout-plans/" + revised.getId()))
                .body(com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse.from(revised));
    }

    @PutMapping("/{workoutPlanId}/weekly-revision")
    @Operation(summary="Create a customized weekly revision preserving the original cycle anchor and origin")
    public ResponseEntity<com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse> reviseWeeklyWorkoutPlan(
            @PathVariable Long userId,@PathVariable Long workoutPlanId,
            @Valid @RequestBody com.gabri.fitcoreapi.workout.dto.ReviseWorkoutPlanRequest request){
        WorkoutPlan revised=workoutPlanService.reviseWeeklyWorkoutPlan(userId,workoutPlanId,
                request.name(),request.description(),request.effectiveDate(),request.days());
        return ResponseEntity.created(URI.create("/api/users/"+userId+"/workout-plans/"+revised.getId()))
                .body(com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse.from(revised));
    }

    @Operation(summary = "Duplicate any workout plan as a new active plan family")
    @PostMapping("/{workoutPlanId}/duplicate")
    public ResponseEntity<com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse> duplicateWorkoutPlan(
            @PathVariable Long userId,
            @PathVariable Long workoutPlanId,
            @Valid @RequestBody com.gabri.fitcoreapi.workout.dto.DuplicateWorkoutPlanRequest request
    ) {
        WorkoutPlan duplicate = workoutPlanService.duplicateWorkoutPlan(
                userId, workoutPlanId, request.name(), request.startDate());
        return ResponseEntity.created(URI.create("/api/users/" + userId + "/workout-plans/" + duplicate.getId()))
                .body(com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse.from(duplicate));
    }

    @Operation(summary = "Get the active workout plan of a user")
    @GetMapping("/active")
    public WorkoutPlanResponse getActiveWorkoutPlan(@Parameter(description = "User id") @PathVariable Long userId) {
        return WorkoutPlanResponse.from(workoutPlanService.getActiveWorkoutPlan(userId));
    }

    @Operation(summary = "Get workout plan history of a user")
    @GetMapping
    public List<WorkoutPlanResponse> getWorkoutPlanHistory(@Parameter(description = "User id") @PathVariable Long userId) {
        return workoutPlanService.getWorkoutPlanHistory(userId)
                .stream()
                .map(WorkoutPlanResponse::from)
                .toList();
    }

    @Operation(summary = "Get a workout plan by id")
    @GetMapping("/{workoutPlanId}")
    public WorkoutPlanResponse getWorkoutPlanById(
            @Parameter(description = "User id") @PathVariable Long userId,
            @Parameter(description = "Workout plan id") @PathVariable Long workoutPlanId
    ) {
        return WorkoutPlanResponse.from(
                workoutPlanService.getWorkoutPlanById(userId, workoutPlanId)
        );
    }
}
