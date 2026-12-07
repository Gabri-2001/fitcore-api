package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.exercise.domain.MovementPattern;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription;
import java.util.*;
import static com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.*;

/** Planned time range, compatible with plan-session-summary.js for valid resolved prescriptions. */
public final class SessionDurationEstimator {
    private SessionDurationEstimator() {}
    public static final String POLICY_VERSION="session-duration-v1";
    public enum RestCategory { COMPOUND, ISOLATION, GENERAL }
    public static RestCategory restCategory(MovementPattern pattern) {
        if(pattern==null) return RestCategory.GENERAL;
        return switch(pattern) {
            case HORIZONTAL_PUSH,VERTICAL_PUSH,HORIZONTAL_PULL,VERTICAL_PULL,SQUAT,HIP_HINGE,LUNGE,HIP_EXTENSION,CARRY -> RestCategory.COMPOUND;
            case ELBOW_FLEXION,ELBOW_EXTENSION,KNEE_EXTENSION,KNEE_FLEXION,HIP_ABDUCTION,HIP_ADDUCTION,
                 ANKLE_PLANTAR_FLEXION,ANKLE_DORSIFLEXION,SHOULDER_ABDUCTION,SHOULDER_FLEXION,
                 SHOULDER_HORIZONTAL_ABDUCTION,WRIST_FLEXION,WRIST_EXTENSION,FOREARM_ROTATION,
                 WRIST_FLEXION_EXTENSION,TRUNK_FLEXION,HIP_TRUNK_FLEXION,ANTI_EXTENSION,ANTI_ROTATION,
                 ANTI_LATERAL_FLEXION,GRIP_ISOMETRIC,ISOLATION -> RestCategory.ISOLATION;
            default -> RestCategory.GENERAL;
        };
    }

    /** Effective sets already reflect rounds; circuitKey is the first step of a canonical circuit. */
    public record ExerciseTiming(int sets, TrainingPrescription.Unit unit, int min, int max,
            TrainingPrescription.CountingMode countingMode, int restSeconds, RestCategory restCategory,
            Integer circuitKey) {
        public ExerciseTiming {
            if(sets<1||min<1||max<min||restSeconds<0||circuitKey!=null&&(circuitKey<1||restSeconds!=0))
                throw new IllegalArgumentException("Invalid timing prescription");
            Objects.requireNonNull(unit);Objects.requireNonNull(countingMode);Objects.requireNonNull(restCategory);
        }
    }
    public record Estimate(Range seconds, long assumedRestPeriods, long configuredRestPeriods,
                           long circuitRestSeconds, int exerciseBlocks) {}
    public record DayEstimate(int dayIndex, Estimate estimate) {}
    /** Null estimate marks an excluded day, not zero duration. Weekly range sums included days only. */
    public record WeekEstimate(String policyVersion, boolean complete, Range includedSeconds,
                               List<DayEstimate> days) {}

    public static Estimate estimate(List<ExerciseTiming> exercises,List<CardioDose> cardio,long circuitRestSeconds) {
        if(circuitRestSeconds<0) throw new IllegalArgumentException("Invalid circuit rest");
        var circuits=new HashSet<Integer>();
        long assumed=0,configured=0;
        int blocks=0;
        var range=new Range(0,0);
        for(var e:List.copyOf(exercises)) {
            long sides=e.countingMode()==TrainingPrescription.CountingMode.PER_SIDE?2:1;
            long low=Math.multiplyExact(Math.multiplyExact((long)e.sets(),e.min()),sides);
            long high=Math.multiplyExact(Math.multiplyExact((long)e.sets(),e.max()),sides);
            if(e.unit()==TrainingPrescription.Unit.REPETITIONS) {
                low=Math.multiplyExact(low,2);high=Math.multiplyExact(high,4);
            }
            range=range.plus(low,high);
            if(e.circuitKey()!=null) {
                if(circuits.add(e.circuitKey())) blocks++;
                continue;
            }
            blocks++;
            long pauses=e.sets()-1L;
            if(e.restSeconds()>0) {
                long rest=Math.multiplyExact(pauses,e.restSeconds());
                range=range.plus(rest,rest);
                configured=Math.addExact(configured,pauses);
            } else {
                long lower=e.restCategory()==RestCategory.COMPOUND?90:60;
                long upper=e.restCategory()==RestCategory.ISOLATION?120:180;
                range=range.plus(Math.multiplyExact(pauses,lower),Math.multiplyExact(pauses,upper));
                assumed=Math.addExact(assumed,pauses);
            }
        }
        if(circuits.isEmpty()&&circuitRestSeconds!=0) throw new IllegalArgumentException("Rest without circuit");
        for(var c:List.copyOf(cardio)) range=range.plus(c.minSeconds(),c.maxSeconds());
        long transitions=Math.max(0,blocks-1L);
        range=range.plus(30*transitions,60*transitions).plus(circuitRestSeconds,circuitRestSeconds);
        return new Estimate(range,assumed,configured,circuitRestSeconds,blocks);
    }
    public static WeekEstimate week(List<DayEstimate> input) {
        var days=List.copyOf(input).stream().sorted(Comparator.comparingInt(DayEstimate::dayIndex)).toList();
        if(days.size()!=7) throw new IllegalArgumentException("Seven duration positions required");
        var total=new Range(0,0);
        boolean complete=true;
        for(int i=0;i<7;i++) {
            var day=days.get(i);
            if(day.dayIndex()!=i+1) throw new IllegalArgumentException("Invalid duration positions");
            if(day.estimate()==null) complete=false;
            else total=total.plus(day.estimate().seconds().min(),day.estimate().seconds().max());
        }
        return new WeekEstimate(POLICY_VERSION,complete,total,days);
    }
}
