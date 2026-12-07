package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.common.dto.ApiErrorResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;

@RestController
@RequestMapping("/api/users/{userId}/personal-planning")
@PreAuthorize("@userAccess.isCurrentUser(#userId)")
@Tag(name="Personal Planning",description="Read-only goal and training context assessment")
public class PersonalPlanningContextController {
    private final PersonalPlanningContextService service;
    private final PersonalExerciseSelectionService exercises;
    private final PersonalVolumeService volume;
    private final PersonalPrescriptionService prescriptions;
    private final PersonalWeeklyStructureService structures;
    private final PersonalCardioMobilityService modalities;
    private final PersonalTimeFitService timeFit;
    private final PersonalProposalService proposals;
    public PersonalPlanningContextController(PersonalPlanningContextService service,PersonalExerciseSelectionService exercises,PersonalVolumeService volume,PersonalPrescriptionService prescriptions,PersonalWeeklyStructureService structures,PersonalCardioMobilityService modalities,PersonalTimeFitService timeFit,PersonalProposalService proposals){this.service=service;this.exercises=exercises;this.volume=volume;this.prescriptions=prescriptions;this.structures=structures;this.modalities=modalities;this.timeFit=timeFit;this.proposals=proposals;}
    @PostMapping("/prepare-generation")
    @Operation(summary="Prepare current versioned inputs for explicit proposal preview; no generation or writes")
    public PersonalProposalService.Prepared prepareGeneration(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return proposals.prepare(userId,request);
    }
    @PostMapping("/preview-proposal")
    @Operation(summary="Materialize an explicit detached draft from current prepared inputs; no activation or writes")
    public PersonalProposalService.Preview previewProposal(@PathVariable Long userId,@RequestBody PersonalProposalService.PreviewRequest request){
        return proposals.preview(userId,request);
    }
    @PostMapping("/time-fit")
    @Operation(summary="Check explicit canonical activity selections against daily and weekly time limits; no plan writes")
    public PersonalTimeFitService.Result timeFit(@PathVariable Long userId,@RequestBody PersonalTimeFitService.Request request){
        return timeFit.inspect(userId,request);
    }
    @PostMapping("/cardio-mobility-options")
    @Operation(summary="Inspect provisional cardio and mobility options and mixed skeletons; no generation or plan writes")
    public PersonalCardioMobilityService.Result modalities(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return modalities.inspect(userId,request);
    }
    @PostMapping("/weekly-structures")
    @Operation(summary="Compare weekly resistance skeletons and potential exposure; no exercise allocation or plan writes")
    public PersonalWeeklyStructureService.Result structures(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return structures.inspect(userId,request);
    }
    @PostMapping("/prescription-options")
    @Operation(summary="Inspect provisional individual exercise options; no allocation, workout generation or plan writes")
    public PersonalPrescriptionService.Result prescriptions(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return prescriptions.inspect(userId,request);
    }
    @PostMapping("/volume-targets")
    @Operation(summary="Inspect provisional resistance exposure preferences and recorded workload; no prescription or plan writes")
    public PersonalVolumeService.Result volume(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return volume.inspect(userId,request);
    }
    @PostMapping("/exercise-candidates")
    @Operation(summary="Inspect audited compatible exercise candidates; no generated plan or prescription")
    public PersonalExerciseSelectionService.Result candidates(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return exercises.inspect(userId,request);
    }
    @PostMapping("/assess-context")
    @Operation(summary="Assess current owned goal/profile and explicit focus; no prescription or plan writes")
    public PersonalPlanningContextService.Result assess(@PathVariable Long userId,@RequestBody PersonalPlanningContextService.Request request){
        return service.assess(userId,request);
    }
    @ExceptionHandler(org.springframework.http.converter.HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> malformed(HttpServletRequest request){
        return ResponseEntity.badRequest().body(new ApiErrorResponse(Instant.now(),400,"Bad Request",
                "Invalid personal planning request",request.getRequestURI()));
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> denied(HttpServletRequest request){
        return ResponseEntity.status(403).body(new ApiErrorResponse(Instant.now(),403,"Forbidden","Access denied",request.getRequestURI()));
    }
}
