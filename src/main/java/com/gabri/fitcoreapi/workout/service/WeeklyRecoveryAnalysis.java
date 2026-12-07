package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.muscle.domain.MuscleRole;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import java.util.*;
import static com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.*;

/** Calendar-day exposure and distribution, never a physiological recovery estimate. */
public final class WeeklyRecoveryAnalysis {
    private WeeklyRecoveryAnalysis() {}
    public static final String POLICY_VERSION = "weekly-recovery-v2";
    public enum Scope { MUSCLE, GROUP }
    public enum ReviewCode { ADJACENT_PRIMARY_EXPOSURE, LOWER_BODY_AND_CARDIO }
    public enum Relation { SAME_DAY, ADJACENT_DAY }

    /** Sets with primary/secondary involvement only; stabilizer counts remain in the base exposure. */
    public record DayExposure(int dayIndex, long primarySets, long secondarySets, long stabilizerSets,
                              double weightedSets, long conventionalExposureSets, long circuitExposureSets,
                              Integer lowestPlannedRir, long exposureSetsWithoutRir) {
        public boolean substantive() { return primarySets>0 || secondarySets>0; }
    }
    /** Relative position gap, not hours. A single observed exposure repeats after seven calendar days. */
    public record Gap(int fromDay, int toDay, int calendarDayGap, boolean crossesCycleBoundary,
                      List<Integer> excludedPositionsBetween) {}
    public record Frequency(String code, List<Integer> primaryDays, List<Integer> secondaryDays,
                            List<Integer> secondaryOnlyDays, List<Integer> substantiveDays,
                            List<Integer> stabilizerOnlyDays, List<DayExposure> exposures, List<Gap> observedGaps,
                            Integer shortestObservedGapDays, Double peakDayWeightedShare) {}
    public record Overlap(Scope scope, String code, DayExposure first, DayExposure next,
                          boolean crossesCycleBoundary, boolean reviewSuggested) {}
    /** Context only: locomotor cardio and lower-body exposure are not equivalent muscle sets. */
    public record CardioOverlap(int resistanceDay, int cardioDay, Relation relation,
                                boolean crossesCycleBoundary, List<String> lowerBodyGroups,
                                List<CardioBreakdown> mainCardio, boolean reviewSuggested) {}
    public record Review(ReviewCode code, String group, int firstDay, int secondDay,
                         boolean crossesCycleBoundary) {}
    public record Report(String policyVersion, boolean selectionComplete, boolean noDetectedMissingMuscleMappings, boolean noDetectedMissingGroupMappings,
                         boolean mappingReviewNeeded, List<Integer> excludedDays,
                         int scheduledActiveDays, int includedActiveDays, int resistanceDays,
                         int conventionalResistanceDays, int circuitDays, int cardioDays, int mobilityDays,
                         List<Frequency> muscles, List<Frequency> muscleGroups, List<Overlap> overlaps,
                         List<CardioOverlap> cardioOverlaps, List<Review> reviews) {}

    private static final Set<String> LOWER_GROUPS=Set.of(MuscleGroup.QUADRICEPS.name(),
            MuscleGroup.HAMSTRINGS.name(),MuscleGroup.GLUTES.name(),MuscleGroup.ADDUCTORS.name(),MuscleGroup.CALVES.name());

    // Called with the canonical ordered inputs/results from the dose engine, avoiding independent dose computation.
    static Report analyze(List<DayInput> days,List<DayResult> results) {
        var excluded=days.stream().filter(d->!d.included()).map(DayInput::dayIndex).toList();
        var muscles=frequencies(days,results,Scope.MUSCLE,excluded);
        var groups=frequencies(days,results,Scope.GROUP,excluded);
        var overlaps=new ArrayList<Overlap>();
        addOverlaps(overlaps,muscles,Scope.MUSCLE);
        addOverlaps(overlaps,groups,Scope.GROUP);
        var cardioOverlaps=cardioOverlaps(results);
        var reviews=new ArrayList<Review>();
        // Emit review notices once per group/pair, while retaining anatomical detail in overlaps.
        for(var o:overlaps) if(o.scope()==Scope.GROUP && o.reviewSuggested())
            reviews.add(new Review(ReviewCode.ADJACENT_PRIMARY_EXPOSURE,o.code(),o.first().dayIndex(),
                    o.next().dayIndex(),o.crossesCycleBoundary()));
        for(var o:cardioOverlaps) if(o.reviewSuggested())
            reviews.add(new Review(ReviewCode.LOWER_BODY_AND_CARDIO,null,o.resistanceDay(),o.cardioDay(),o.crossesCycleBoundary()));
        return new Report(POLICY_VERSION,excluded.isEmpty(),
                results.stream().allMatch(d->d.summary().noDetectedMissingMuscleMappings()),
                results.stream().allMatch(d->d.summary().noDetectedMissingGroupMappings()),
                results.stream().anyMatch(d->!d.summary().mappingIssues().isEmpty()),excluded,
                (int)days.stream().filter(d->d.dayType()!=WorkoutDayType.REST).count(),
                (int)days.stream().filter(d->d.included()&&d.dayType()!=WorkoutDayType.REST).count(),
                (int)days.stream().filter(d->d.exercises().stream().anyMatch(ExerciseDose::resistance)).count(),
                (int)results.stream().filter(d->d.summary().conventionalResistanceSets()>0).count(),
                (int)results.stream().filter(d->d.summary().circuitStationSets()>0).count(),
                (int)results.stream().filter(d->d.summary().cardioSeconds().max()>0).count(),
                (int)days.stream().filter(d->d.exercises().stream().anyMatch(e->
                        e.category()==com.gabri.fitcoreapi.exercise.domain.ExerciseCategory.MOBILITY)).count(),
                muscles,groups,List.copyOf(overlaps),cardioOverlaps,List.copyOf(reviews));
    }

    private static List<Frequency> frequencies(List<DayInput> days,List<DayResult> results,Scope scope,List<Integer> excluded) {
        var byCode=new TreeMap<String,List<DayExposure>>();
        for(int i=0;i<results.size();i++) {
            var day=days.get(i);
            var summary=results.get(i).summary();
            for(var exposure:scope==Scope.MUSCLE?summary.muscles():summary.muscleGroups()) {
                long conventional=0,circuit=0,unknownRir=0;
                Integer minRir=null;
                for(var e:day.exercises()) {
                    if(!e.resistance() || e.activations().stream().noneMatch(a->(scope==Scope.MUSCLE?a.usable():a.usableForGroup())
                            && a.role()!=MuscleRole.STABILIZER
                            && (scope==Scope.MUSCLE?a.muscleCode():a.group().name()).equals(exposure.code()))) continue;
                    if(e.circuitStation()) circuit=Math.addExact(circuit,e.sets());
                    else conventional=Math.addExact(conventional,e.sets());
                    if(e.rirMin()==null) unknownRir=Math.addExact(unknownRir,e.sets());
                    else minRir=minRir==null?e.rirMin():Math.min(minRir,e.rirMin());
                }
                byCode.computeIfAbsent(exposure.code(),k->new ArrayList<>()).add(new DayExposure(day.dayIndex(),
                        exposure.primarySets(),exposure.secondarySets(),exposure.stabilizerSets(),
                        exposure.estimatedWeightedSets(),conventional,circuit,minRir,unknownRir));
            }
        }
        var result=new ArrayList<Frequency>();
        byCode.forEach((code,exposures)->{
            var primary=positions(exposures,e->e.primarySets()>0);
            var secondary=positions(exposures,e->e.secondarySets()>0);
            var secondaryOnly=positions(exposures,e->e.primarySets()==0&&e.secondarySets()>0);
            var substantive=positions(exposures,DayExposure::substantive);
            var stabilizerOnly=positions(exposures,e->!e.substantive()&&e.stabilizerSets()>0);
            var gaps=new ArrayList<Gap>();
            for(int i=0;i<substantive.size();i++) {
                int from=substantive.get(i),to=substantive.get((i+1)%substantive.size());
                boolean wrap=i==substantive.size()-1;
                int distance=wrap?7-from+to:to-from;
                var between=new ArrayList<Integer>();
                for(int step=1;step<distance;step++) {
                    int position=(from-1+step)%7+1;
                    if(excluded.contains(position)) between.add(position);
                }
                gaps.add(new Gap(from,to,distance,wrap,List.copyOf(between)));
            }
            Integer shortest=gaps.stream().map(Gap::calendarDayGap).min(Integer::compareTo).orElse(null);
            double sum=exposures.stream().mapToDouble(DayExposure::weightedSets).sum();
            Double peak=sum==0?null:exposures.stream().mapToDouble(DayExposure::weightedSets).max().orElseThrow()/sum;
            result.add(new Frequency(code,primary,secondary,secondaryOnly,substantive,stabilizerOnly,List.copyOf(exposures),
                    List.copyOf(gaps),shortest,peak));
        });
        return List.copyOf(result);
    }
    private static List<Integer> positions(List<DayExposure> exposures,java.util.function.Predicate<DayExposure> test) {
        return exposures.stream().filter(test).map(DayExposure::dayIndex).toList();
    }
    private static void addOverlaps(List<Overlap> result,List<Frequency> frequencies,Scope scope) {
        for(var f:frequencies) for(var gap:f.observedGaps()) if(gap.calendarDayGap()==1) {
            var first=f.exposures().stream().filter(e->e.dayIndex()==gap.fromDay()).findFirst().orElseThrow();
            var next=f.exposures().stream().filter(e->e.dayIndex()==gap.toDay()).findFirst().orElseThrow();
            result.add(new Overlap(scope,f.code(),first,next,gap.crossesCycleBoundary(),
                    first.primarySets()>0||next.primarySets()>0));
        }
    }

    private static List<CardioOverlap> cardioOverlaps(List<DayResult> results) {
        var output=new ArrayList<CardioOverlap>();
        for(var strength:results) {
            if(!strength.included()) continue;
            var lower=strength.summary().muscleGroups().stream()
                    .filter(e->LOWER_GROUPS.contains(e.code())&&(e.primarySets()>0||e.secondarySets()>0))
                    .map(Exposure::code).toList();
            if(lower.isEmpty()) continue;
            for(var aerobic:results) {
                if(!aerobic.included()) continue;
                int a=strength.dayIndex(),b=aerobic.dayIndex();
                int diff=Math.abs(a-b);
                if(diff!=0&&diff!=1&&diff!=6) continue;
                var main=aerobic.summary().cardioBreakdown().stream()
                        .filter(c->c.phase()==CardioPrescription.Phase.MAIN).toList();
                if(main.isEmpty()) continue;
                output.add(new CardioOverlap(a,b,diff==0?Relation.SAME_DAY:Relation.ADJACENT_DAY,diff==6,
                        lower,main,main.stream().anyMatch(c->c.intensity()!=CardioPrescription.Intensity.EASY)));
            }
        }
        return List.copyOf(output);
    }
}
