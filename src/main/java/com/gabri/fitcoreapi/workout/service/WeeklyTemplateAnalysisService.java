package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.exercise.repository.ExerciseMuscleActivationRepository;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.WorkoutWeekTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

/** Read-only adapter from exact weekly definitions to the pure planned-dose engine. */
@Service
@Transactional(readOnly=true)
public class WeeklyTemplateAnalysisService {
    private final WorkoutWeekTemplateRepository weeks;
    private final ExerciseMuscleActivationRepository activations;

    public WeeklyTemplateAnalysisService(WorkoutWeekTemplateRepository weeks,
                                         ExerciseMuscleActivationRepository activations) {
        this.weeks=weeks;
        this.activations=activations;
    }

    public record DaySelectionReport(int dayIndex, TemplateValidationService.Report report) {}
    public record Result(String code, int version, List<DaySelectionReport> selections,
                         WeeklyTrainingAnalysis.Report analysis, SessionDurationEstimator.WeekEstimate duration,
                         WorkoutDayTemplate.ExperienceLevel experienceLevel, Set<WorkoutWeekTemplate.ProgramGoal> goals,
                         WorkoutWeekTemplate.ReviewStatus reviewStatus, WorkoutWeekTemplate.PublicationStatus publicationStatus) {}
    private record Selected(int order, WorkoutTemplateExercise option, int effectiveSets, boolean circuit) {}
    private record ResolvedDay(int index, WorkoutDayType type, boolean included, List<Selected> exercises,
                               List<WeeklyTrainingAnalysis.CardioDose> cardio) {}

    public Result analyze(String code,int version,Set<TemplateCapability> inventory) {
        return analyze(code,version,inventory,Map.of());
    }

    /** Preference key is relative day position, then exercise step, then option order. */
    public Result analyze(String code,int version,Set<TemplateCapability> inventory,
                          Map<Integer,Map<Integer,Integer>> preferencesByDay) {
        var available=Set.copyOf(Objects.requireNonNull(inventory,"Explicit inventory is required"));
        var preferences=new TreeMap<Integer,Map<Integer,Integer>>();
        Map.copyOf(Objects.requireNonNull(preferencesByDay)).forEach((day,choices)->{
            if(day<1||day>7) throw new BusinessRuleException("Unknown weekly position: "+day);
            preferences.put(day,Map.copyOf(choices));
        });
        var week=weeks.findByCodeAndVersion(code,version)
                .orElseThrow(()->new ResourceNotFoundException("Weekly template version not found"));
        var resolved=new ArrayList<ResolvedDay>();
        var reports=new ArrayList<DaySelectionReport>();
        var selectedIds=new TreeSet<Long>();
        var durations=new ArrayList<SessionDurationEstimator.DayEstimate>();
        for(var slot:week.getDays()) {
            var day=slot.getDayTemplate();
            var report=TemplateValidationService.validate(day,available,preferences.getOrDefault(slot.getDayIndex(),Map.of()));
            reports.add(new DaySelectionReport(slot.getDayIndex(),report));
            if(!report.readyForGeneration()) {
                // Exclude the whole non-executable occurrence. This avoids counting incomplete circuits
                // or duplicate selections as if they were a valid prescription.
                resolved.add(new ResolvedDay(slot.getDayIndex(),day.getDayType(),false,List.of(),List.of()));
                durations.add(new SessionDurationEstimator.DayEstimate(slot.getDayIndex(),null));
                continue;
            }
            var options=new ArrayList<Selected>();
            var cardio=new ArrayList<WeeklyTrainingAnalysis.CardioDose>();
            var timing=new ArrayList<SessionDurationEstimator.ExerciseTiming>();
            for(var block:day.getExecutionBlocks()) {
                for(var step:block.steps()) {
                    if(step.isCardio()) {
                        var p=step.cardioBlock().getPrescription();
                        cardio.add(new WeeklyTrainingAnalysis.CardioDose(step.order(),p.getModality(),p.getPhase(),
                                p.getIntensity(),p.getDurationMinSeconds(),p.getDurationMaxSeconds()));
                    } else {
                        var choice=report.resolution().steps().stream().filter(s->s.order()==step.order())
                                .findFirst().orElseThrow().selected();
                        var option=step.options().stream().filter(o->o.getOptionOrder()==choice.optionOrder()
                                &&o.getVariant().getCode().equals(choice.variantCode())).findFirst().orElseThrow();
                        int sets=block.isCircuit()?block.circuit().getRounds():option.getPrescription().getSets();
                        options.add(new Selected(step.order(),option,sets,block.isCircuit()));
                        selectedIds.add(option.getVariant().getId());
                        var p=option.getPrescription();
                        timing.add(new SessionDurationEstimator.ExerciseTiming(sets,p.getUnit(),p.getTargetMin(),p.getTargetMax(),
                                p.getCountingMode(),p.getRestSeconds(),SessionDurationEstimator.restCategory(option.getVariant().getExercise().getMovementPattern()),
                                block.isCircuit()?block.circuit().getFirstExerciseOrder():null));
                    }
                }
            }
            resolved.add(new ResolvedDay(slot.getDayIndex(),day.getDayType(),true,List.copyOf(options),List.copyOf(cardio)));
            long circuitRest=day.getCircuits().stream().mapToLong(WorkoutTemplateCircuit::getPlannedRestSeconds).reduce(0L,Math::addExact);
            durations.add(new SessionDurationEstimator.DayEstimate(slot.getDayIndex(),SessionDurationEstimator.estimate(timing,cardio,circuitRest)));
        }

        // Load selected mappings once; never fetch or count unselected alternatives.
        var byVariant=new HashMap<Long,List<WeeklyTrainingAnalysis.Activation>>();
        if(!selectedIds.isEmpty()) for(var a:activations.findByExerciseVariantIdIn(List.copyOf(selectedIds))) {
            var m=a.getMuscle();
            byVariant.computeIfAbsent(a.getExerciseVariant().getId(),ignored->new ArrayList<>())
                    .add(new WeeklyTrainingAnalysis.Activation(m.getCode(),m.getMuscleGroup(),a.getRole(),
                            a.getEvidenceLevel(),a.getMappingVersion(),m.isVisualOnlyRegion(),m.isActive()));
        }
        var input=new ArrayList<WeeklyTrainingAnalysis.DayInput>();
        for(var day:resolved) {
            var exercises=day.exercises().stream().map(s->{
                var v=s.option().getVariant();
                var p=s.option().getPrescription();
                return new WeeklyTrainingAnalysis.ExerciseDose(s.order(),v.getCode(),v.getExercise().getExerciseCategory(),
                        v.getContractionType(),s.effectiveSets(),p.getUnit(),p.getTargetMin(),p.getTargetMax(),p.getCountingMode(),
                        s.circuit(),byVariant.getOrDefault(v.getId(),List.of()),p.getTargetRirMin(),p.getTargetRirMax());
            }).toList();
            input.add(new WeeklyTrainingAnalysis.DayInput(day.index(),day.type(),day.included(),exercises,day.cardio()));
        }
        return new Result(week.getCode(),week.getVersion(),List.copyOf(reports),WeeklyTrainingAnalysis.analyze(input),
                SessionDurationEstimator.week(durations),week.getExperienceLevel(),week.getGoals(),week.getReviewStatus(),week.getPublicationStatus());
    }
}
