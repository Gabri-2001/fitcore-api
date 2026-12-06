package com.gabri.fitcoreapi.workout.web;

import com.gabri.fitcoreapi.common.dto.ApiErrorResponse;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.service.WeeklyProgramCatalogService;
import com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService;
import com.gabri.fitcoreapi.workout.service.WeeklyPlanDraftService;
import com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService;
import com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse;
import java.time.LocalDate;
import java.net.URI;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/users/{userId}/workout-week-templates")
@PreAuthorize("@userAccess.isCurrentUser(#userId)")
@Tag(name="Weekly Workout Programs",description="Versioned catalogue, compatibility previews and explicit plan imports")
public class WorkoutWeekTemplateController {
    private final WeeklyProgramCatalogService catalog;
    private final WeeklyPlanImportService imports;
    public WorkoutWeekTemplateController(WeeklyProgramCatalogService catalog,WeeklyPlanImportService imports){this.catalog=catalog;this.imports=imports;}

    @GetMapping
    @Operation(summary="List eligible explicit program versions; availableDays is comma-separated relative positions")
    public List<WeeklyProgramCatalogService.Summary> list(@PathVariable Long userId,
            @RequestParam(required=false) String goal,@RequestParam(required=false) String experienceLevel,
            @RequestParam(required=false) String availableDays,@RequestParam(required=false) String version,
            @RequestParam(required=false) String query) {
        Set<Integer> days=null;
        if(availableDays!=null) {
            var values=new ArrayList<Integer>();
            if(!availableDays.isBlank())for(String value:availableDays.split(",",-1))values.add(positive(value.strip(),"availableDays"));
            days=positions(values);
        }
        return catalog.list(parse(WorkoutWeekTemplate.ProgramGoal.class,goal,"goal"),
                parse(WorkoutDayTemplate.ExperienceLevel.class,experienceLevel,"experienceLevel"),days,
                version==null?null:positive(version,"version"),query);
    }
    @GetMapping("/{code}/versions/{version}")
    @Operation(summary="Inspect exact weekly version and neutral day definitions")
    public WeeklyProgramCatalogService.Detail detail(@PathVariable Long userId,@PathVariable String code,@PathVariable String version) {
        return catalog.detail(code,positive(version,"version"));
    }

    public record Preference(Integer dayIndex,Integer stepOrder,Integer optionOrder) {}
    public record SessionBudget(Integer dayIndex,Integer maxMinutes) {}
    public record PreviewRequest(List<String> inventory,List<Preference> preferences,List<Integer> availableDays,
                                 List<SessionBudget> sessionBudgets,Integer maxWeeklyMinutes,String experienceLevel) {}

    @PostMapping("/{code}/versions/{version}/preview")
    @Operation(summary="Evaluate selected occurrences and constraints without creating or changing any plan")
    public WeeklyProgramCatalogService.Preview preview(@PathVariable Long userId,@PathVariable String code,
            @PathVariable String version,@RequestBody PreviewRequest request) {
        var parsed=parseSelection(request);
        return catalog.preview(code,positive(version,"version"),parsed.inventory(),parsed.preferences(),parsed.constraints());
    }

    public record PrepareRequest(PreviewRequest selection,String name,String description,LocalDate anchorDate) {}
    public record ConfirmRequest(PrepareRequest draft,String confirmationFingerprint,Long expectedActivePlanId,
                                 boolean confirmActivation,boolean acknowledgeWarnings,boolean acknowledgeInternalCandidate) {}
    private record ParsedSelection(Set<TemplateCapability> inventory,Map<Integer,Map<Integer,Integer>> preferences,
                                   WeeklyProgramValidationService.Constraints constraints) {}

    @PostMapping("/{code}/versions/{version}/prepare-import")
    @Operation(summary="Prepare an exact canonical import; does not write or activate a plan")
    public WeeklyPlanImportService.Prepared prepareImport(@PathVariable Long userId,@PathVariable String code,
            @PathVariable String version,@RequestBody PrepareRequest request){
        return imports.prepare(userId,importRequest(code,version,request));
    }

    @PostMapping("/{code}/versions/{version}/confirm-import")
    @Operation(summary="Revalidate and atomically activate a confirmed weekly plan revision")
    public ResponseEntity<WorkoutPlanDetailResponse> confirmImport(@PathVariable Long userId,@PathVariable String code,
            @PathVariable String version,@RequestBody ConfirmRequest request){
        if(request==null)throw new BusinessRuleException("Import confirmation required");
        var result=imports.confirm(userId,new WeeklyPlanImportService.Confirmation(importRequest(code,version,request.draft()),
                request.confirmationFingerprint(),request.expectedActivePlanId(),request.confirmActivation(),
                request.acknowledgeWarnings(),request.acknowledgeInternalCandidate()));
        return ResponseEntity.created(URI.create("/api/users/"+userId+"/workout-plans/"+result.id())).body(result);
    }

    private static WeeklyPlanImportService.Request importRequest(String code,String version,PrepareRequest request){
        if(request==null)throw new BusinessRuleException("Import draft required");
        var parsed=parseSelection(request.selection());
        return new WeeklyPlanImportService.Request(new WeeklyPlanDraftService.Selection(code,positive(version,"version"),
                parsed.inventory(),parsed.preferences(),parsed.constraints(),request.anchorDate()),request.name(),request.description());
    }

    private static ParsedSelection parseSelection(PreviewRequest request){
        if(request==null||request.inventory()==null)throw new BusinessRuleException("Explicit inventory required");
        if(request.inventory().size()>TemplateCapability.values().length)throw new BusinessRuleException("Too many inventory entries");
        var inventory=EnumSet.noneOf(TemplateCapability.class);
        for(String item:request.inventory()) {
            if(item==null||item.isBlank()||!inventory.add(parse(TemplateCapability.class,item,"inventory capability")))
                throw new BusinessRuleException("Invalid or duplicate inventory capability");
        }
        var preferences=new TreeMap<Integer,Map<Integer,Integer>>();
        if(request.preferences()!=null) {
            if(request.preferences().size()>700)throw new BusinessRuleException("Too many option preferences");
            for(var p:request.preferences()) {
                if(p==null||!position(p.dayIndex())||p.stepOrder()==null||p.stepOrder()<1||p.optionOrder()==null||p.optionOrder()<1)
                    throw new BusinessRuleException("Invalid weekly option preference");
                if(preferences.computeIfAbsent(p.dayIndex(),d->new TreeMap<>()).putIfAbsent(p.stepOrder(),p.optionOrder())!=null)
                    throw new BusinessRuleException("Duplicate preference for day and step");
            }
        }
        var days=request.availableDays()==null?Set.of(1,2,3,4,5,6,7):positions(request.availableDays());
        var budgets=new TreeMap<Integer,Integer>();
        if(request.sessionBudgets()!=null) {
            if(request.sessionBudgets().size()>7)throw new BusinessRuleException("Too many session budgets");
            for(var b:request.sessionBudgets()) {
                if(b==null||!position(b.dayIndex())||b.maxMinutes()==null||b.maxMinutes()<1||b.maxMinutes()>1440
                        ||budgets.putIfAbsent(b.dayIndex(),b.maxMinutes())!=null)
                    throw new BusinessRuleException("Invalid or duplicate session budget");
            }
        }
        if(request.maxWeeklyMinutes()!=null&&(request.maxWeeklyMinutes()<1||request.maxWeeklyMinutes()>10080))
            throw new BusinessRuleException("Invalid weekly time budget");
        var constraints=new WeeklyProgramValidationService.Constraints(days,budgets,request.maxWeeklyMinutes(),
                parse(WorkoutDayTemplate.ExperienceLevel.class,request.experienceLevel(),"experienceLevel"));
        return new ParsedSelection(inventory,preferences,constraints);
    }
    private static boolean position(Integer value){return value!=null&&value>=1&&value<=7;}
    private static Set<Integer> positions(List<Integer> values) {
        if(values.size()>7)throw new BusinessRuleException("Too many available days");
        var result=new TreeSet<Integer>();
        for(Integer d:values)if(!position(d)||!result.add(d))throw new BusinessRuleException("Invalid or duplicate available day");
        return result;
    }
    private static <E extends Enum<E>> E parse(Class<E> type,String value,String field) {
        if(value==null)return null;
        try{return Enum.valueOf(type,value);}
        catch(IllegalArgumentException ex){throw new BusinessRuleException("Invalid "+field);}
    }
    private static int positive(String value,String field) {
        try{int v=Integer.parseInt(value);if(v>0)return v;}
        catch(NumberFormatException ignored){}
        throw new BusinessRuleException("Invalid "+field);
    }
    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> malformed(HttpServletRequest request) {
        return ResponseEntity.badRequest().body(new ApiErrorResponse(Instant.now(),400,"Bad Request","Invalid weekly program request",request.getRequestURI()));
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> denied(HttpServletRequest request) {
        return ResponseEntity.status(403).body(new ApiErrorResponse(Instant.now(),403,"Forbidden","Access denied",request.getRequestURI()));
    }
}
