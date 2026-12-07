package com.gabri.fitcoreapi.workout.web;

import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.service.TemplateCatalogService;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/users/{userId}/workout-templates")
@PreAuthorize("@userAccess.isCurrentUser(#userId)")
@Tag(name="Workout Templates",description="Read-only previews of the reviewed technical library; no plan activation")
public class WorkoutTemplateController {
    private final TemplateCatalogService catalog;
    public WorkoutTemplateController(TemplateCatalogService catalog){this.catalog=catalog;}

    @GetMapping
    @Operation(summary="List current beginner templates with optional filters")
    public List<TemplateCatalogService.Summary> list(@PathVariable Long userId,
            @RequestParam(required=false) String dayType,@RequestParam(required=false) String experienceLevel,
            @RequestParam(required=false) String query){
        return catalog.list(parse(WorkoutDayType.class,dayType,"dayType"),
            parse(WorkoutDayTemplate.ExperienceLevel.class,experienceLevel,"experienceLevel"),query);
    }

    @GetMapping("/{code}/versions/{version}")
    @Operation(summary="Inspect a template without assuming user equipment")
    public TemplateCatalogService.Detail detail(@PathVariable Long userId,@PathVariable String code,@PathVariable String version){
        return catalog.detail(code,parseVersion(version));
    }

    public record OptionPreference(Integer stepOrder,Integer optionOrder) {}
    public record PreviewRequest(List<String> inventory,List<OptionPreference> preferences) {
        public PreviewRequest(List<String> inventory){this(inventory,null);}
    }
    @PostMapping("/{code}/versions/{version}/preview")
    @Operation(summary="Evaluate template against explicit inventory; no saved plan is created")
    public TemplateCatalogService.Preview preview(@PathVariable Long userId,@PathVariable String code,
            @PathVariable String version,@RequestBody PreviewRequest request){
        if(request==null||request.inventory()==null)throw new BusinessRuleException("Explicit inventory required");
        if(request.inventory().size()>TemplateCapability.values().length)throw new BusinessRuleException("Too many inventory entries");
        var inventory=EnumSet.noneOf(TemplateCapability.class);
        for(String item:request.inventory()){
            if(item==null||item.isBlank())throw new BusinessRuleException("Invalid inventory capability");
            var capability=parse(TemplateCapability.class,item,"inventory capability");
            if(!inventory.add(capability))throw new BusinessRuleException("Duplicate inventory capability: "+item);
        }
        var preferences=new HashMap<Integer,Integer>();
        if(request.preferences()!=null){
            if(request.preferences().size()>100)throw new BusinessRuleException("Too many option preferences");
            for(var pref:request.preferences()){
                if(pref==null||pref.stepOrder()==null||pref.optionOrder()==null||pref.stepOrder()<1||pref.optionOrder()<1)
                    throw new BusinessRuleException("Invalid option preference");
                if(preferences.putIfAbsent(pref.stepOrder(),pref.optionOrder())!=null)
                    throw new BusinessRuleException("Duplicate preference for step "+pref.stepOrder());
            }
        }
        return catalog.preview(code,parseVersion(version),inventory,preferences);
    }

    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public org.springframework.http.ResponseEntity<com.gabri.fitcoreapi.common.dto.ApiErrorResponse> malformed(
            jakarta.servlet.http.HttpServletRequest request){
        return org.springframework.http.ResponseEntity.badRequest().body(new com.gabri.fitcoreapi.common.dto.ApiErrorResponse(
                java.time.Instant.now(),400,"Bad Request","Invalid template request",request.getRequestURI()));
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public org.springframework.http.ResponseEntity<com.gabri.fitcoreapi.common.dto.ApiErrorResponse> denied(
            jakarta.servlet.http.HttpServletRequest request){
        return org.springframework.http.ResponseEntity.status(403).body(new com.gabri.fitcoreapi.common.dto.ApiErrorResponse(
                java.time.Instant.now(),403,"Forbidden","Access denied",request.getRequestURI()));
    }

    private static <E extends Enum<E>> E parse(Class<E> type,String value,String field){
        if(value==null)return null;
        try{return Enum.valueOf(type,value);}
        catch(IllegalArgumentException ex){throw new BusinessRuleException("Invalid "+field+": "+value);}
    }
    private static int parseVersion(String value){
        try{int v=Integer.parseInt(value);if(v>0)return v;}
        catch(NumberFormatException ignored){}
        throw new BusinessRuleException("Invalid template version");
    }
}
