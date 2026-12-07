package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.goal.repository.GoalProfileRepository;
import com.gabri.fitcoreapi.progress.domain.ProgressRecord;
import com.gabri.fitcoreapi.progress.repository.ProgressRecordRepository;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalGoalAlignment.*;

/** Read-only snapshot of current owned inputs. Generation must revalidate exact references later. */
@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalPlanningContextService {
    private final UserRepository users;
    private final TrainingProfileRepository profiles;
    private final GoalProfileRepository goals;
    private final ProgressRecordRepository progress;
    public PersonalPlanningContextService(UserRepository users,TrainingProfileRepository profiles,GoalProfileRepository goals,ProgressRecordRepository progress){
        this.users=users;this.profiles=profiles;this.goals=goals;this.progress=progress;
    }
    public record Request(ProgramGoal trainingFocus,boolean confirmNoMusclePriorities,
                          Integer expectedTrainingProfileVersion,Long expectedGoalId,Integer expectedGoalVersion,
                          List<com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality> cardioExcludedModalities){
        public Request(ProgramGoal trainingFocus,boolean confirmNoMusclePriorities,Integer expectedTrainingProfileVersion,
                       Long expectedGoalId,Integer expectedGoalVersion){
            this(trainingFocus,confirmNoMusclePriorities,expectedTrainingProfileVersion,expectedGoalId,expectedGoalVersion,null);
        }
        public Request{
            if(cardioExcludedModalities!=null){
                if(cardioExcludedModalities.stream().anyMatch(Objects::isNull)||new HashSet<>(cardioExcludedModalities).size()!=cardioExcludedModalities.size())
                    throw new IllegalArgumentException("Invalid or duplicate cardiovascular exclusion");
                cardioExcludedModalities=List.copyOf(cardioExcludedModalities);
            }
        }
    }
    public record Result(PersonalPlanningContext context,PersonalPlanningReadiness.Report readiness,
                         PersonalGoalAlignment.Report alignment,List<Issue> contextIssues,
                         boolean readyForCandidateSelection,boolean canGenerate,boolean canSave){
        public Result{contextIssues=List.copyOf(contextIssues);}
    }

    public Result assess(Long userId,Request request){
        return assessOn(userId,request,LocalDate.now(ZoneOffset.UTC));
    }
    // Reference date supplied internally for deterministic tests; not client controlled.
    Result assessOn(Long userId,Request request,LocalDate today){
        if(request==null)throw new BusinessRuleException("Planning context request required");
        if(request.expectedTrainingProfileVersion()!=null&&request.expectedTrainingProfileVersion()<0
                ||(request.expectedGoalId()==null)!=(request.expectedGoalVersion()==null)
                ||request.expectedGoalId()!=null&&(request.expectedGoalId()<1||request.expectedGoalVersion()<1))
            throw new BusinessRuleException("Invalid expected profile references");
        var user=users.findById(userId).orElseThrow(()->new ResourceNotFoundException("User not found"));
        var profile=profiles.findFirstByUserIdOrderByVersionDesc(userId).orElse(null);
        var goal=goals.findByUserAndActiveTrue(user).orElse(null);
        if(request.expectedTrainingProfileVersion()!=null&&request.expectedTrainingProfileVersion()!=(profile==null?0:profile.getVersion())
                ||request.expectedGoalId()!=null&&(goal==null||!request.expectedGoalId().equals(goal.getId())
                ||!request.expectedGoalVersion().equals(goal.getVersion())))
            throw new BusinessRuleException("Planning inputs changed; reload current profiles");
        var issues=new ArrayList<Issue>();
        var s=profile==null?new TrainingProfile.Snapshot(null,null,null,null,null,null):profile.snapshot();
        PersonalPlanningContext.GoalSnapshot g=null;Targets targets=null;
        if(goal!=null){
            Integer sessions=goal.getTargetTrainingDaysPerWeek();
            var priorities=goal.getPriorityMuscleGroups();
            if(sessions!=null&&(sessions<1||sessions>7)){
                issues.add(new Issue(Severity.BLOCKER,Code.LEGACY_GOAL_INPUT_INVALID,null));sessions=null;
            }
            if(new HashSet<>(priorities).size()!=priorities.size()){
                issues.add(new Issue(Severity.BLOCKER,Code.LEGACY_GOAL_INPUT_INVALID,null));priorities=null;
            }
            // Legacy GoalProfile stores an empty list even when the question was never answered.
            if(priorities!=null&&priorities.isEmpty()&&!request.confirmNoMusclePriorities())priorities=null;
            g=new PersonalPlanningContext.GoalSnapshot(goal.getId(),goal.getVersion(),goal.getGoalType(),
                    request.trainingFocus(),sessions,priorities,goal.getTargetDate());
            targets=new Targets(goal.getTargetWeightKg(),goal.getTargetBodyFatPercentage(),goal.getTargetMuscleMassKg(),goal.getStartDate());
        }
        Integer age=user.getAge();if(age!=null&&(age<0||age>130))age=null;
        var context=new PersonalPlanningContext(userId,today,age,profile==null?null:profile.getVersion(),
                s.experience(),s.guidance(),s.scope(),g,s.availability(),s.inventory(),s.excludedVariantCodes());
        var baselines=new EnumMap<Metric,Measurement>(Metric.class);
        if(targets!=null){
            if(targets.weightKg()!=null)progress.findFirstByUserIdAndRecordDateLessThanEqualAndWeightKgIsNotNullOrderByRecordDateDesc(userId,today)
                    .ifPresent(r->baselines.put(Metric.WEIGHT_KG,measurement(r,Metric.WEIGHT_KG)));
            if(targets.bodyFatPercentage()!=null)progress.findFirstByUserIdAndRecordDateLessThanEqualAndBodyFatPercentageIsNotNullOrderByRecordDateDesc(userId,today)
                    .ifPresent(r->baselines.put(Metric.BODY_FAT_PERCENTAGE,measurement(r,Metric.BODY_FAT_PERCENTAGE)));
            if(targets.muscleMassKg()!=null)progress.findFirstByUserIdAndRecordDateLessThanEqualAndMuscleMassKgIsNotNullOrderByRecordDateDesc(userId,today)
                    .ifPresent(r->baselines.put(Metric.MUSCLE_MASS_KG,measurement(r,Metric.MUSCLE_MASS_KG)));
        }
        var readiness=PersonalPlanningReadiness.inspect(context);
        var alignment=PersonalGoalAlignment.assess(context,targets,baselines);
        return new Result(context,readiness,alignment,issues,readiness.inputReady()&&alignment.structuralChecksPassed()&&issues.isEmpty(),false,false);
    }
    private static Measurement measurement(ProgressRecord r,Metric m){
        return new Measurement(r.getId(),r.getRecordDate(),switch(m){
            case WEIGHT_KG->r.getWeightKg();case BODY_FAT_PERCENTAGE->r.getBodyFatPercentage();case MUSCLE_MASS_KG->r.getMuscleMassKg();});
    }
}
