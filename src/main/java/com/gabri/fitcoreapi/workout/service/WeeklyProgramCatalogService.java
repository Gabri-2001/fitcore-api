package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.WorkoutWeekTemplateRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class WeeklyProgramCatalogService {
    private static final String PREFIX="fitcore-beginner-week-";
    private static final List<String> ORDER=List.of("full-body-2","full-body-3","upper-lower-4",
            "strength-endurance","conditioning","cardio-mobility").stream().map(s->PREFIX+s).toList();
    private static final Set<String> REVISED=Set.of(PREFIX+"full-body-2",PREFIX+"full-body-3",
            PREFIX+"upper-lower-4",PREFIX+"strength-endurance");
    private final WorkoutWeekTemplateRepository weeks;
    private final WeeklyProgramValidationService validator;
    private final boolean internalPreview;

    public WeeklyProgramCatalogService(WorkoutWeekTemplateRepository weeks,WeeklyProgramValidationService validator,
            @Value("${app.fitcore.weekly.internal-preview-enabled:false}") boolean internalPreview,Environment environment) {
        this.weeks=weeks;
        this.validator=validator;
        // An explicit switch AND local profile are required. Never enable internal candidates in prod.
        this.internalPreview=internalPreview && environment.acceptsProfiles(Profiles.of("local & !prod"));
    }

    public record DaySummary(int dayIndex,String label,String code,int version,String name,WorkoutDayType dayType,
                             boolean rest,int exerciseCount,int cardioBlockCount,int circuitCount) {}
    public record Summary(String code,int version,String name,String description,
                          WorkoutDayTemplate.ExperienceLevel experienceLevel,List<WorkoutWeekTemplate.ProgramGoal> goals,
                          int activeDays,List<DaySummary> days,WorkoutWeekTemplate.ReviewStatus reviewStatus,
                          WorkoutWeekTemplate.PublicationStatus publicationStatus,boolean developmentPreview) {}
    public record DayDetail(int dayIndex,String label,TemplateCatalogService.Detail definition) {}
    public record Detail(Summary program,String eligibilityRationale,String instructions,List<DayDetail> days) {}
    public record DayPreview(int dayIndex,boolean definitionValid,boolean readyForGeneration,
                             List<TemplateValidationService.Issue> issues,TemplateEquipmentResolver.Resolution resolution) {}
    public record Preview(Summary program,String policyVersion,boolean definitionValid,boolean technicalReady,
                          boolean approvedForPublication,boolean previewOnly,boolean canSave,
                          WeeklyProgramValidationService.Constraints constraints,List<DayPreview> selections,
                          WeeklyTrainingAnalysis.Report analysis,SessionDurationEstimator.WeekEstimate duration,
                          List<WeeklyProgramValidationService.Issue> issues) {}

    /** List all explicitly eligible versions, never choose latest implicitly. No inventory inferred. */
    public List<Summary> list(WorkoutWeekTemplate.ProgramGoal goal,WorkoutDayTemplate.ExperienceLevel level,
                              Set<Integer> availableDays,Integer version,String query) {
        if(query!=null&&query.length()>120)throw new BusinessRuleException("Search must not exceed 120 characters");
        if(version!=null&&version<1)throw new BusinessRuleException("Invalid weekly version");
        if(availableDays!=null&&availableDays.stream().anyMatch(d->d==null||d<1||d>7))
            throw new BusinessRuleException("Invalid available position");
        String term=normalize(query);
        return weeks.findByCodeIn(ORDER).stream().filter(this::exposed)
                .filter(w->version==null||w.getVersion()==version)
                .filter(w->goal==null||w.getGoals().contains(goal))
                .filter(w->level==null||w.getExperienceLevel()==level)
                .filter(w->availableDays==null||w.getDays().stream().allMatch(d->d.isRest()||availableDays.contains(d.getDayIndex())))
                .filter(w->term.isEmpty()||normalize(w.getName()+" "+w.getCode()+" "+Objects.toString(w.getDescription(),"")).contains(term))
                .filter(WeeklyProgramCatalogService::validDefinition)
                .sorted(Comparator.comparingInt((WorkoutWeekTemplate w)->ORDER.indexOf(w.getCode())).thenComparingInt(WorkoutWeekTemplate::getVersion))
                .map(this::summary).toList();
    }

    public Detail detail(String code,int version) {
        var w=load(code,version);
        return new Detail(summary(w),w.getEligibilityRationale(),w.getInstructions(),
                w.getDays().stream().map(d->new DayDetail(d.getDayIndex(),d.getLabel(),
                        TemplateCatalogService.describe(d.getDayTemplate()))).toList());
    }

    public Preview preview(String code,int version,Set<TemplateCapability> inventory,
                           Map<Integer,Map<Integer,Integer>> preferences,WeeklyProgramValidationService.Constraints constraints) {
        var w=load(code,version);
        var report=validator.validate(code,version,inventory,preferences,constraints);
        var result=report.result();
        return new Preview(summary(w),report.policyVersion(),report.definitionValid(),report.readyForGeneration(),
                report.approvedForPublication(),true,false,report.constraints(),result.selections().stream()
                .map(d->new DayPreview(d.dayIndex(),d.report().definitionValid(),d.report().readyForGeneration(),
                        d.report().issues(),d.report().resolution())).toList(),result.analysis(),result.duration(),report.issues());
    }

    private WorkoutWeekTemplate load(String code,int version) {
        if(!allowed(code,version))throw unavailable();
        var w=weeks.findByCodeAndVersion(code,version).filter(this::exposed).orElseThrow(WeeklyProgramCatalogService::unavailable);
        if(!validDefinition(w))throw new BusinessRuleException("Weekly definition is not valid for preview");
        return w;
    }
    private static boolean allowed(String code,int version) {
        return code!=null&&ORDER.contains(code)&&(version==1||version==2&&REVISED.contains(code));
    }
    private boolean exposed(WorkoutWeekTemplate w) {
        if(!allowed(w.getCode(),w.getVersion())||w.getExperienceLevel()!=WorkoutDayTemplate.ExperienceLevel.BEGINNER)return false;
        if(w.getPublicationStatus()==WorkoutWeekTemplate.PublicationStatus.PUBLISHED)
            return w.getReviewStatus()==WorkoutWeekTemplate.ReviewStatus.APPROVED;
        return internalPreview && w.getPublicationStatus()==WorkoutWeekTemplate.PublicationStatus.INTERNAL;
    }
    private static boolean validDefinition(WorkoutWeekTemplate w) {
        var days=w.getDays();
        return days.size()==7&&!w.getGoals().isEmpty()&&w.getActiveDayCount()>0
                &&days.stream().map(WorkoutWeekTemplateDay::getDayIndex).toList().equals(List.of(1,2,3,4,5,6,7))
                &&days.stream().allMatch(d->(d.isRest()||d.getDayTemplate().getExperienceLevel().ordinal()<=w.getExperienceLevel().ordinal())
                        &&TemplateValidationService.validateDefinition(d.getDayTemplate()).stream()
                        .noneMatch(i->i.severity()==TemplateValidationService.Severity.ERROR));
    }
    private Summary summary(WorkoutWeekTemplate w) {
        return new Summary(w.getCode(),w.getVersion(),w.getName(),w.getDescription(),w.getExperienceLevel(),
                w.getGoals().stream().sorted().toList(),Math.toIntExact(w.getActiveDayCount()),w.getDays().stream().map(d->{
            var t=d.getDayTemplate();
            return new DaySummary(d.getDayIndex(),d.getLabel(),t.getCode(),t.getVersion(),t.getName(),t.getDayType(),
                    d.isRest(),t.getPrimaryExercises().size(),t.getCardioBlocks().size(),t.getCircuits().size());
        }).toList(),w.getReviewStatus(),w.getPublicationStatus(),w.getPublicationStatus()==WorkoutWeekTemplate.PublicationStatus.INTERNAL);
    }
    private static ResourceNotFoundException unavailable() {
        return new ResourceNotFoundException("Weekly program version not available in selector");
    }
    private static String normalize(String s) {
        return s==null?"":Normalizer.normalize(s.strip().toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}+","");
    }
}
