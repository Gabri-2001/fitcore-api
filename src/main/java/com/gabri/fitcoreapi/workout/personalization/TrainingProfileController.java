package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.common.dto.ApiErrorResponse;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.time.Instant;
import java.util.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;

@RestController
@RequestMapping("/api/users/{userId}/training-profiles")
@PreAuthorize("@userAccess.isCurrentUser(#userId)")
@Tag(name="Training Profiles",description="Owned versioned training preferences and availability")
public class TrainingProfileController {
    private final TrainingProfileService profiles;
    public TrainingProfileController(TrainingProfileService profiles){this.profiles=profiles;}
    public record SessionBudget(Integer position,Integer minutes){}
    public record AvailabilityRequest(List<Integer> positions,List<SessionBudget> budgets,Integer weeklyMinutes){}
    public record ProfileRequest(ExperienceLevel experience,GuidancePreference guidance,ScopeDeclaration scope,
            AvailabilityRequest availability,List<TemplateCapability> inventory,List<String> excludedVariantCodes){}
    public record SaveRequest(Integer expectedVersion,ProfileRequest profile){}

    @GetMapping("/active")
    public TrainingProfileService.Response current(@PathVariable Long userId){return profiles.current(userId);}
    @GetMapping
    public List<TrainingProfileService.Response> history(@PathVariable Long userId){return profiles.history(userId);}
    @GetMapping("/versions/{version}")
    public TrainingProfileService.Response version(@PathVariable Long userId,@PathVariable int version){
        if(version<1)throw new BusinessRuleException("Invalid profile version");
        return profiles.version(userId,version);
    }
    @PutMapping("/active")
    public TrainingProfileService.Response save(@PathVariable Long userId,@RequestBody SaveRequest request){
        if(request==null||request.profile()==null)throw new BusinessRuleException("Explicit profile snapshot required");
        return profiles.save(userId,request.expectedVersion(),snapshot(request.profile()));
    }
    static TrainingProfile.Snapshot snapshot(ProfileRequest p){
        try{
            var input=p.availability();Availability a=null;
            if(input!=null){
                Map<Integer,Integer> budgets=null;
                if(input.budgets()!=null){
                    if(input.budgets().size()>7)throw new IllegalArgumentException("Too many session budgets");
                    budgets=new TreeMap<>();
                    for(var b:input.budgets()){
                        if(b==null||b.position()==null||b.minutes()==null||budgets.putIfAbsent(b.position(),b.minutes())!=null)
                            throw new IllegalArgumentException("Invalid or duplicate session budget");
                    }
                }
                a=new Availability(unique(input.positions(),7),budgets,input.weeklyMinutes());
            }
            return new TrainingProfile.Snapshot(p.experience(),p.guidance(),p.scope(),a,
                    unique(p.inventory(),TemplateCapability.values().length),unique(p.excludedVariantCodes(),100));
        }catch(IllegalArgumentException ex){throw new BusinessRuleException(ex.getMessage());}
    }
    private static <T> Set<T> unique(List<T> values,int max){
        if(values==null)return null;
        if(values.size()>max||values.stream().anyMatch(Objects::isNull)||new HashSet<>(values).size()!=values.size())
            throw new IllegalArgumentException("Invalid, duplicate or excessive profile entries");
        return Set.copyOf(values);
    }
    @ExceptionHandler({org.springframework.http.converter.HttpMessageNotReadableException.class,
            org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiErrorResponse> malformed(HttpServletRequest request){
        return ResponseEntity.badRequest().body(new ApiErrorResponse(Instant.now(),400,"Bad Request",
                "Invalid training profile request",request.getRequestURI()));
    }
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> denied(HttpServletRequest request){
        return ResponseEntity.status(403).body(new ApiErrorResponse(Instant.now(),403,"Forbidden","Access denied",request.getRequestURI()));
    }
}
