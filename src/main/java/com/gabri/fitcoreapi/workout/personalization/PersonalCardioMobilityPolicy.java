package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.*;
import com.gabri.fitcoreapi.workout.domain.TrainingPrescription.*;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.CardioDose;
import java.util.*;

/** Provisional options derived from the reviewed V50 library; not allocated activities. */
public final class PersonalCardioMobilityPolicy {
    private PersonalCardioMobilityPolicy(){}
    public static final String VERSION="personal-cardio-mobility-v1";
    public enum Issue { CARDIO_EXCLUSIONS_UNCONFIRMED, LEGACY_CARDIO_EXCLUSION_UNRESOLVED,
        NO_ELIGIBLE_CARDIO, NO_ELIGIBLE_MOBILITY, MOBILITY_METADATA_REVIEW, MOBILITY_FOCUS_EVIDENCE_LIMITED, TIME_FIT_PENDING }
    public record Block(Phase phase,Intensity intensity,int minSeconds,int maxSeconds,String instructions){
        public Block{Objects.requireNonNull(phase);Objects.requireNonNull(intensity);
            if(minSeconds<1||maxSeconds<minSeconds)throw new IllegalArgumentException("Invalid block");}
        public CardioPrescription prescription(Modality modality){
            return new CardioPrescription(modality,phase,intensity,minSeconds,maxSeconds,null);
        }
    }
    public record CardioOption(Modality modality,PersonalExerciseSelection.Fit focusFit,List<Block> blocks){
        public CardioOption{blocks=List.copyOf(blocks);}
        public int minimumSeconds(){return blocks.stream().mapToInt(Block::minSeconds).sum();}
        public int maximumSeconds(){return blocks.stream().mapToInt(Block::maxSeconds).sum();}
        public List<CardioDose> doses(int firstOrder){
            if(firstOrder<1)throw new IllegalArgumentException("Invalid first order");
            var out=new ArrayList<CardioDose>();
            for(var b:blocks)out.add(new CardioDose(firstOrder++,modality,b.phase(),b.intensity(),b.minSeconds(),b.maxSeconds()));
            return List.copyOf(out);
        }
    }
    public record MobilityOption(String variantCode,String exerciseCode,PersonalExerciseSelection.Fit focusFit,
            int sets,Unit unit,int min,int max,CountingMode countingMode,int restSeconds,String instructions,boolean focusEvidenceLimited){
        public TrainingPrescription prescription(){return new TrainingPrescription(sets,unit,min,max,countingMode,null,null,restSeconds);}
        public SessionDurationEstimator.ExerciseTiming timing(){
            return new SessionDurationEstimator.ExerciseTiming(sets,unit,min,max,countingMode,restSeconds,
                    SessionDurationEstimator.RestCategory.GENERAL,null);
        }
    }
    public record Report(String policyVersion,String evidencePolicyVersion,PersonalTrainingPolicy.ReviewStatus reviewStatus,
            List<CardioOption> cardio,List<MobilityOption> mobility,List<String> mobilityMetadataReviewCodes,List<Issue> issues,
            boolean allocationEstablished,boolean timeFitEstablished,boolean canGenerate,boolean canSave){
        public Report{cardio=List.copyOf(cardio);mobility=List.copyOf(mobility);mobilityMetadataReviewCodes=List.copyOf(mobilityMetadataReviewCodes);issues=List.copyOf(issues);}
    }
    private record MobilityRule(int min,int max,CountingMode mode,Laterality laterality,String instructions){}
    private static final Map<String,MobilityRule> MOBILITY=Map.of(
        "shoulderArmCirclesBodyweightStanding",new MobilityRule(12,20,CountingMode.TOTAL,Laterality.BILATERAL,"6–10 círculos en cada dirección, repartidos por igual."),
        "thoracicRotationBodyweightSideLying",new MobilityRule(6,8,CountingMode.PER_SIDE,Laterality.UNILATERAL,"Movimiento suave y cómodo; completar ambos lados."),
        "hipRotation9090BodyweightSeated",new MobilityRule(6,8,CountingMode.PER_SIDE,Laterality.ALTERNATING,"Movimiento suave y cómodo; completar ambos lados."),
        "ankleDorsiflexionMobilityBodyweightWall",new MobilityRule(6,10,CountingMode.PER_SIDE,Laterality.UNILATERAL,"Apoyo estable; movimiento cómodo en ambos lados."));
    static boolean matchesReviewedMobility(String code,ContractionType contraction,Laterality laterality,String unit){
        var rule=MOBILITY.get(code);
        return rule!=null&&contraction==ContractionType.DYNAMIC&&laterality==rule.laterality()&&Unit.REPETITIONS.name().equals(unit);
    }
    public static Report inspect(PersonalPlanningContext ctx,PersonalExerciseSelection.Report pool,PersonalCardioSelection.Report cardioPool){
        if(!PersonalPlanningReadiness.inspect(ctx).inputReady())throw new IllegalArgumentException("Complete planning context required");
        Objects.requireNonNull(pool);Objects.requireNonNull(cardioPool);
        if(!PersonalExerciseSelection.POLICY_VERSION.equals(pool.policyVersion())||
                !PersonalExerciseSelection.REQUIREMENTS_VERSION.equals(pool.requirementsVersion())||
                !PersonalCardioSelection.POLICY_VERSION.equals(cardioPool.policyVersion()))
            throw new IllegalArgumentException("Current candidate policies required");
        var issues=new ArrayList<Issue>();var cardio=new ArrayList<CardioOption>();var mobility=new ArrayList<MobilityOption>();
        var review=new TreeSet<String>();var focus=ctx.goal().trainingFocus();
        if(focus!=ProgramGoal.MOBILITY){
            if(!cardioPool.exclusionsConfirmed())issues.add(Issue.CARDIO_EXCLUSIONS_UNCONFIRMED);
            if(!cardioPool.unresolvedLegacyExclusions().isEmpty())issues.add(Issue.LEGACY_CARDIO_EXCLUSION_UNRESOLVED);
            if(cardioPool.exclusionsConfirmed()&&cardioPool.unresolvedLegacyExclusions().isEmpty())
                for(var c:cardioPool.candidates()){
                    if(c.status()!=PersonalExerciseSelection.Status.ELIGIBLE||c.focusFit()==PersonalExerciseSelection.Fit.OUTSIDE||
                            !ctx.inventory().containsAll(BeginnerTemplateRequirements.forCardio(c.modality()))||!c.reasons().isEmpty())continue;
                    if(c.modality()!=Modality.WALK&&c.modality()!=Modality.STATIONARY_BIKE)continue;
                    int upper=focus==ProgramGoal.AEROBIC_ENDURANCE&&c.modality()==Modality.WALK?1200:900;
                    // Same modality throughout. Easy preparation and cool-down are separate blocks.
                    cardio.add(new CardioOption(c.modality(),c.focusFit(),List.of(
                        new Block(Phase.WARM_UP,Intensity.EASY,300,300,"Comenzar a ritmo suave."),
                        new Block(Phase.MAIN,Intensity.MODERATE,600,upper,"Ritmo conversacional; reducir esfuerzo o detenerse si no resulta tolerable."),
                        new Block(Phase.COOL_DOWN,Intensity.EASY,300,300,"Reducir progresivamente el ritmo."))));
                }
            if(cardio.isEmpty())issues.add(Issue.NO_ELIGIBLE_CARDIO);
        }
        for(var c:pool.rankedCandidates()){
            if(c.category()!=ExerciseCategory.MOBILITY||c.status()!=PersonalExerciseSelection.Status.ELIGIBLE||
                    c.focusFit()==PersonalExerciseSelection.Fit.OUTSIDE||c.requirements()==null||
                    !ctx.inventory().containsAll(c.requirements())||ctx.excludedVariantCodes().contains(c.code()))continue;
            var rule=MOBILITY.get(c.code());
            if(!matchesReviewedMobility(c.code(),c.contraction(),c.laterality(),c.defaultUnit())){
                review.add(c.code());continue;
            }
            mobility.add(new MobilityOption(c.code(),c.exerciseCode(),c.focusFit(),1,Unit.REPETITIONS,rule.min(),rule.max(),
                    rule.mode(),30,rule.instructions(),c.reasons().contains(PersonalExerciseSelection.Reason.FOCUS_EVIDENCE_UNCERTAIN)));
        }
        if(!review.isEmpty())issues.add(Issue.MOBILITY_METADATA_REVIEW);
        if(mobility.stream().anyMatch(MobilityOption::focusEvidenceLimited))issues.add(Issue.MOBILITY_FOCUS_EVIDENCE_LIMITED);
        if(mobility.isEmpty())issues.add(Issue.NO_ELIGIBLE_MOBILITY);
        cardio.sort(Comparator.comparing(CardioOption::modality));
        mobility.sort(Comparator.comparing(MobilityOption::variantCode));
        issues.add(Issue.TIME_FIT_PENDING);
        return new Report(VERSION,PersonalTrainingPolicy.VERSION,PersonalTrainingPolicy.ReviewStatus.INTERNAL_REVIEW_REQUIRED,
                cardio,mobility,List.copyOf(review),issues,false,false,false,false);
    }
}
