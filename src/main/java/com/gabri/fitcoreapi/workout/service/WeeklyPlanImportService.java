package com.gabri.fitcoreapi.workout.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.WorkoutPlan;
import com.gabri.fitcoreapi.workout.dto.WorkoutPlanDetailResponse;
import com.gabri.fitcoreapi.workout.dto.WorkoutDayResponse;
import com.gabri.fitcoreapi.workout.repository.WorkoutPlanRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.security.MessageDigest;
import java.util.*;

/** Two-step canonical import; confirmation is an optimistic content check, not an authorization token. */
@Service
public class WeeklyPlanImportService {
    private final WeeklyPlanDraftService drafts;
    private final UserRepository users;
    private final WorkoutPlanRepository plans;
    private final ObjectMapper json;
    private final boolean internalImport;
    public WeeklyPlanImportService(WeeklyPlanDraftService drafts,UserRepository users,WorkoutPlanRepository plans,
            ObjectMapper mapper,@Value("${app.fitcore.weekly.internal-import-enabled:false}") boolean internalImport,
            Environment environment){
        this.drafts=drafts;this.users=users;this.plans=plans;
        this.json=mapper.copy().enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        this.internalImport=internalImport&&environment.acceptsProfiles(Profiles.of("local & !prod"));
    }
    public record Request(WeeklyPlanDraftService.Selection selection,String name,String description) {
        public Request {
            if(selection==null||name==null||name.isBlank()||name.length()>120||description!=null&&description.length()>1000)
                throw new BusinessRuleException("Invalid weekly plan metadata");
            name=name.strip();
        }
    }
    public record ActivePlan(Long id,String name,int version,LocalDate startDate) {}
    public record Prepared(String confirmationFingerprint,ActivePlan activePlan,boolean replacesActivePlan,
                           boolean internalCandidate,boolean warningsRequireAcknowledgement,
                           WorkoutPlanDetailResponse draft,List<WeeklyProgramValidationService.Issue> issues) {}
    public record Confirmation(Request request,String confirmationFingerprint,Long expectedActivePlanId,
                               boolean confirmActivation,boolean acknowledgeWarnings,boolean acknowledgeInternalCandidate) {}
    private record Checked(WeeklyPlanDraftService.Draft draft,WorkoutPlan current,Prepared prepared) {}
    private record FingerprintData(String schema,Long userId,String code,int version,String name,String description,
                                   LocalDate anchor,List<String> inventory,Map<Integer,Map<Integer,Integer>> preferences,
                                   Set<Integer> availableDays,Map<Integer,Integer> budgets,Integer weeklyBudget,String experience,
                                   WorkoutPlanDetailResponse active,List<WorkoutDayResponse> days,
                                   String reviewStatus,String publicationStatus,String validationPolicy,
                                   WeeklyTrainingAnalysis.Report analysis,SessionDurationEstimator.WeekEstimate duration,
                                   List<String> issues) {}
    @Transactional(readOnly=true)
    public Prepared prepare(Long userId,Request request){
        var user=users.findById(userId).orElseThrow(()->new ResourceNotFoundException("User not found"));
        return check(user,request).prepared();
    }
    @Transactional
    public WorkoutPlanDetailResponse confirm(Long userId,Confirmation confirmation){
        if(confirmation==null||confirmation.request()==null||!confirmation.confirmActivation()
                ||confirmation.confirmationFingerprint()==null||!confirmation.confirmationFingerprint().matches("[0-9a-f]{64}"))
            throw new BusinessRuleException("Explicit activation and a prepared confirmation fingerprint are required");
        // All plan writers use this same user lock. Re-read active state only after acquiring it.
        var user=users.findForTemplatePlanUpdate(userId).orElseThrow(()->new ResourceNotFoundException("User not found"));
        var checked=check(user,confirmation.request());
        var prepared=checked.prepared();var current=checked.current();
        if(!Objects.equals(confirmation.expectedActivePlanId(),current==null?null:current.getId())
                ||!MessageDigest.isEqual(prepared.confirmationFingerprint().getBytes(java.nio.charset.StandardCharsets.US_ASCII),
                    confirmation.confirmationFingerprint().getBytes(java.nio.charset.StandardCharsets.US_ASCII)))
            throw new BusinessRuleException("Weekly draft or active plan changed; prepare again");
        if(prepared.warningsRequireAcknowledgement()&&!confirmation.acknowledgeWarnings())
            throw new BusinessRuleException("Acknowledge the current review warnings before activation");
        if(prepared.internalCandidate()&&!confirmation.acknowledgeInternalCandidate())
            throw new BusinessRuleException("Acknowledge the internal candidate is not professionally approved");
        var request=confirmation.request();var date=request.selection().anchorDate();
        var canonical=checked.draft().plan();
        var next=new WorkoutPlan(current==null?UUID.randomUUID():current.getPlanGroupId(),
                request.name(),request.description(),current==null?1:current.getVersion()+1,true,date,null);
        next.setUser(user);
        next.recordWeeklyOrigin(canonical.getSourceWeekTemplateCode(),canonical.getSourceWeekTemplateVersion(),date);
        for(var day:canonical.getWorkoutDays())next.addWorkoutDay(day);
        if(current!=null){
            next.setPreviousPlan(current);
            // Same-day replacement follows the existing plan version convention; IDs disambiguate history.
            current.deactivate(date.isAfter(current.getStartDate())?date.minusDays(1):current.getStartDate());
            plans.flush();
        }
        // Flush the complete aggregate; any error rolls back both the new plan and deactivation.
        return WorkoutPlanDetailResponse.from(plans.saveAndFlush(next));
    }
    private Checked check(User user,Request request){
        if(request==null)throw new BusinessRuleException("Weekly import request required");
        var selection=request.selection();
        var date=selection.anchorDate();
        if(date.isAfter(LocalDate.now(ZoneOffset.UTC)))
            throw new BusinessRuleException("Future activation is not supported; choose today or an earlier date");
        var current=plans.findByUserAndActiveTrue(user).orElse(null);
        if(current!=null&&date.isBefore(current.getStartDate()))
            throw new BusinessRuleException("Replacement cannot start before the active plan");
        var draft=drafts.materialize(selection);
        var preview=draft.preview();
        boolean internal=preview.program().developmentPreview();
        if(!preview.approvedForPublication()&&!(internal&&internalImport))
            throw new BusinessRuleException("Program is not authorized for import");
        var original= draft.detail();
        var detail=new WorkoutPlanDetailResponse(null,null,request.name(),request.description(),
                current==null?1:current.getVersion()+1,false,date,null,original.days(),
                original.sourceWeekTemplateCode(),original.sourceWeekTemplateVersion(),original.cycleAnchorDate());
        var constraints=selection.constraints();
        var fingerprint=new FingerprintData("weekly-import-v1",user.getId(),selection.code(),selection.version(),
                request.name(),request.description(),date,selection.inventory().stream().map(Enum::name).sorted().toList(),
                selection.preferences(),new TreeSet<>(constraints.availableDays()),constraints.maxSessionMinutes(),
                constraints.maxWeeklyMinutes(),constraints.experienceLevel()==null?null:constraints.experienceLevel().name(),
                current==null?null:WorkoutPlanDetailResponse.from(current),detail.days(),
                preview.program().reviewStatus().name(),preview.program().publicationStatus().name(),
                preview.policyVersion(),preview.analysis(),preview.duration(),
                preview.issues().stream().map(this::issueJson).sorted().toList());
        var prepared=new Prepared(hash(fingerprint),current==null?null:new ActivePlan(current.getId(),current.getName(),
                current.getVersion(),current.getStartDate()),current!=null,internal,!preview.issues().isEmpty(),detail,preview.issues());
        return new Checked(draft,current,prepared);
    }
    private String issueJson(WeeklyProgramValidationService.Issue issue){
        try{return json.writeValueAsString(issue);}
        catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("Cannot serialize warning",e);}
    }
    private String hash(FingerprintData value){
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(value)));}
        catch(java.security.NoSuchAlgorithmException|com.fasterxml.jackson.core.JsonProcessingException e){
            throw new IllegalStateException("Cannot fingerprint weekly draft",e);
        }
    }
}
