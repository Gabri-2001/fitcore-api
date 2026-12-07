package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.muscle.domain.MuscleGroup;
import com.gabri.fitcoreapi.muscle.domain.MuscleRole;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Activation;
import java.util.*;

/** Deterministic candidate eligibility and ordering, not a prescription or a claim of optimality. */
public final class PersonalExerciseSelection {
    private PersonalExerciseSelection(){}
    public static final String POLICY_VERSION="personal-exercise-selection-v3";
    public static final String REQUIREMENTS_VERSION=PersonalCandidateRequirements.VERSION;
    public enum Status { ELIGIBLE, REVIEW_REQUIRED, BLOCKED, UNAUDITED }
    public enum Fit { MAIN, SUPPORT, OUTSIDE }
    public enum Technique { BEGINNER_LIBRARY_CONTEXT, ADDITIONAL_AUDIT_CONTEXT, REVIEW_REQUIRED, UNKNOWN }
    public enum Reason { INACTIVE, USER_EXCLUDED, REQUIREMENTS_UNAUDITED, MISSING_CAPABILITIES,
        CAUTION_FLAG, TECHNIQUE_DEPENDENT, NOT_RECOMMENDED, OUTSIDE_FOCUS,
        PRIMARY_MAPPING_MISSING, PRIMARY_EVIDENCE_UNCERTAIN, FOCUS_EVIDENCE_UNCERTAIN,
        GROUP_ONLY_MAPPING, OTHER_MAPPING_UNCERTAIN, TECHNICAL_METADATA_MISSING, EXPERIENCE_POLICY_REVIEW }
    public record Variant(String code,String name,String exerciseCode,ExerciseCategory category,MovementPattern pattern,
            ContractionType contraction,Laterality laterality,String defaultUnit,boolean active,boolean caution,
            Practicality practicality,EvidenceLevel focusEvidence,Set<TemplateCapability> requirements,List<Activation> activations) {
        public Variant {
            Objects.requireNonNull(code);Objects.requireNonNull(exerciseCode);Objects.requireNonNull(category);
            Objects.requireNonNull(pattern);
            requirements=requirements==null?null:Set.copyOf(requirements);activations=List.copyOf(activations);
        }
    }
    public record GroupEvidence(MuscleGroup group,MuscleRole role,boolean reliable,boolean regionalOnly){}
    public record Candidate(String code,String name,String exerciseCode,ExerciseCategory category,MovementPattern pattern,
            ContractionType contraction,Laterality laterality,String defaultUnit,Status status,Fit focusFit,Technique technique,
            Set<TemplateCapability> requirements,List<TemplateCapability> missing,List<GroupEvidence> groups,List<Reason> reasons) {
        public Candidate{
            requirements=requirements==null?null:Collections.unmodifiableSet(new TreeSet<>(requirements));
            missing=List.copyOf(missing);groups=List.copyOf(groups);reasons=List.copyOf(reasons);
        }
    }
    /** Same base and movement family only: not interchangeable prescriptions. */
    public record AlternativeFamily(String exerciseCode,MovementPattern pattern,ExerciseCategory category,List<String> variantCodes){
        public AlternativeFamily{variantCodes=List.copyOf(variantCodes);}
    }
    public record Report(String policyVersion,String requirementsVersion,int inspectedVariants,int auditedVariants,
            int unauditedVariants,int eligibleVariants,int reviewRequiredVariants,int blockedVariants,
            List<Candidate> rankedCandidates,List<Candidate> reviewedNonEligible,List<String> unauditedExcludedCodes,
            List<AlternativeFamily> alternativeFamilies,List<MuscleGroup> prioritiesWithoutReliablePrimaryCandidate,
            boolean mainExerciseCandidateAvailable,boolean completeProgrammeEstablished){
        public Report{rankedCandidates=List.copyOf(rankedCandidates);reviewedNonEligible=List.copyOf(reviewedNonEligible);
            unauditedExcludedCodes=List.copyOf(unauditedExcludedCodes);alternativeFamilies=List.copyOf(alternativeFamilies);
            prioritiesWithoutReliablePrimaryCandidate=List.copyOf(prioritiesWithoutReliablePrimaryCandidate);}
    }
    public static Report select(PersonalPlanningContext context,List<Variant> variants){
        if(!PersonalPlanningReadiness.inspect(context).inputReady())throw new IllegalArgumentException("Complete planning context required");
        Objects.requireNonNull(variants);
        if(variants.stream().map(Variant::code).distinct().count()!=variants.size())throw new IllegalArgumentException("Duplicate variant code");
        var priorities=context.goal().priorities().stream().filter(g->g!=MuscleGroup.FULL_BODY).toList();
        var rows=variants.stream().map(v->evaluate(context,v)).toList();
        var ranked=rows.stream().filter(c->c.status()==Status.ELIGIBLE).sorted((a,b)->compare(a,b,priorities)).toList();
        var rejected=rows.stream().filter(c->c.requirements()!=null&&c.status()!=Status.ELIGIBLE)
                .sorted(Comparator.comparing(Candidate::code)).toList();
        var unauditedExcluded=rows.stream().filter(c->c.requirements()==null&&c.reasons().contains(Reason.USER_EXCLUDED))
                .map(Candidate::code).sorted().toList();
        var families=new LinkedHashMap<List<String>,List<Candidate>>();
        for(var c:ranked)families.computeIfAbsent(List.of(c.exerciseCode(),c.pattern().name(),c.category().name()),k->new ArrayList<>()).add(c);
        var alternatives=families.values().stream().filter(l->l.size()>1).map(l->new AlternativeFamily(l.getFirst().exerciseCode(),
                l.getFirst().pattern(),l.getFirst().category(),l.stream().map(Candidate::code).toList())).toList();
        var uncovered=priorities.stream().filter(g->ranked.stream().noneMatch(c->priority(c,g)==2)).toList();
        int audited=(int)rows.stream().filter(c->c.requirements()!=null).count();
        return new Report(POLICY_VERSION,REQUIREMENTS_VERSION,rows.size(),audited,rows.size()-audited,ranked.size(),
                (int)rows.stream().filter(c->c.status()==Status.REVIEW_REQUIRED).count(),
                (int)rows.stream().filter(c->c.status()==Status.BLOCKED).count(),ranked,rejected,unauditedExcluded,alternatives,uncovered,
                ranked.stream().anyMatch(c->c.focusFit()==Fit.MAIN),false);
    }
    private static Candidate evaluate(PersonalPlanningContext c,Variant v){
        var reasons=EnumSet.noneOf(Reason.class);
        boolean unaudited=v.requirements()==null;
        if(!v.active())reasons.add(Reason.INACTIVE);
        if(c.excludedVariantCodes().contains(v.code()))reasons.add(Reason.USER_EXCLUDED);
        if(unaudited)reasons.add(Reason.REQUIREMENTS_UNAUDITED);
        var missing=unaudited?List.<TemplateCapability>of():v.requirements().stream().filter(x->!c.inventory().contains(x)).sorted().toList();
        if(!missing.isEmpty())reasons.add(Reason.MISSING_CAPABILITIES);
        if(v.caution())reasons.add(Reason.CAUTION_FLAG);
        if(PersonalCandidateRequirements.requiresIntermediate(v.code())&&c.experience()==com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER)
            reasons.add(Reason.EXPERIENCE_POLICY_REVIEW);
        if(v.practicality()==Practicality.TECHNIQUE_DEPENDENT)reasons.add(Reason.TECHNIQUE_DEPENDENT);
        if(v.practicality()==Practicality.NOT_RECOMMENDED)reasons.add(Reason.NOT_RECOMMENDED);
        var fit=fit(c.goal().trainingFocus(),v.category());
        if(fit==Fit.OUTSIDE)reasons.add(Reason.OUTSIDE_FOCUS);
        var groups=groupEvidence(v.activations());
        if(!unaudited){
            if(v.contraction()==null||v.laterality()==null||v.defaultUnit()==null||v.defaultUnit().isBlank()||v.practicality()==null)
                reasons.add(Reason.TECHNICAL_METADATA_MISSING);
            if(v.focusEvidence()!=EvidenceLevel.HIGH&&v.focusEvidence()!=EvidenceLevel.MEDIUM)reasons.add(Reason.FOCUS_EVIDENCE_UNCERTAIN);
            if(v.category()==ExerciseCategory.STRENGTH||v.category()==ExerciseCategory.CORE){
                if(groups.stream().noneMatch(g->g.role()==MuscleRole.PRIMARY))reasons.add(Reason.PRIMARY_MAPPING_MISSING);
                else if(groups.stream().noneMatch(g->g.role()==MuscleRole.PRIMARY&&g.reliable()))reasons.add(Reason.PRIMARY_EVIDENCE_UNCERTAIN);
            }
            if(v.activations().stream().anyMatch(a->a.usableForGroup()&&a.groupOnly()))reasons.add(Reason.GROUP_ONLY_MAPPING);
            if(v.activations().stream().anyMatch(a->a.usableForGroup()&&a.role()!=MuscleRole.STABILIZER&&!reliable(a)))
                reasons.add(Reason.OTHER_MAPPING_UNCERTAIN);
        }
        boolean hard=reasons.stream().anyMatch(r->switch(r){
            case INACTIVE,USER_EXCLUDED,MISSING_CAPABILITIES,NOT_RECOMMENDED,OUTSIDE_FOCUS->true;default->false;});
        // V38 mobility has deliberately LOW focus evidence and no strength activation claims.
        // Only the exact V50 mobility definitions may enter an internal movement option with this warning.
        boolean limitedMobility=v.category()==ExerciseCategory.MOBILITY&&v.focusEvidence()==EvidenceLevel.LOW
                &&PersonalCardioMobilityPolicy.matchesReviewedMobility(v.code(),v.contraction(),v.laterality(),v.defaultUnit());
        boolean review=reasons.stream().anyMatch(r->switch(r){
            case CAUTION_FLAG,TECHNIQUE_DEPENDENT,PRIMARY_MAPPING_MISSING,PRIMARY_EVIDENCE_UNCERTAIN,
                    TECHNICAL_METADATA_MISSING,EXPERIENCE_POLICY_REVIEW->true;
            case FOCUS_EVIDENCE_UNCERTAIN->!limitedMobility;default->false;});
        var status=unaudited?Status.UNAUDITED:hard?Status.BLOCKED:review?Status.REVIEW_REQUIRED:Status.ELIGIBLE;
        var technique=unaudited?Technique.UNKNOWN:
                v.caution()||v.practicality()==Practicality.TECHNIQUE_DEPENDENT||v.practicality()==Practicality.NOT_RECOMMENDED
                        ||reasons.contains(Reason.EXPERIENCE_POLICY_REVIEW)
                        ?Technique.REVIEW_REQUIRED:PersonalCandidateRequirements.additional(v.code())?Technique.ADDITIONAL_AUDIT_CONTEXT:Technique.BEGINNER_LIBRARY_CONTEXT;
        return new Candidate(v.code(),v.name(),v.exerciseCode(),v.category(),v.pattern(),v.contraction(),v.laterality(),
                v.defaultUnit(),status,fit,technique,v.requirements(),missing,groups,List.copyOf(reasons));
    }
    private static boolean reliable(Activation a){return !a.uncertain()&&a.mappingVersion()!=null&&a.mappingVersion()>0;}
    private static List<GroupEvidence> groupEvidence(List<Activation> activations){
        var byGroup=new EnumMap<MuscleGroup,List<Activation>>(MuscleGroup.class);
        for(var a:activations)if(a.usableForGroup()&&a.role()!=MuscleRole.STABILIZER)
            byGroup.computeIfAbsent(a.group(),k->new ArrayList<>()).add(a);
        return byGroup.entrySet().stream().map(e->{
            var strongest=e.getValue().stream().anyMatch(a->a.role()==MuscleRole.PRIMARY)?MuscleRole.PRIMARY:MuscleRole.SECONDARY;
            var rows=e.getValue().stream().filter(a->a.role()==strongest).toList();
            boolean reliable=rows.stream().anyMatch(PersonalExerciseSelection::reliable);
            var supporting=reliable?rows.stream().filter(PersonalExerciseSelection::reliable).toList():rows;
            return new GroupEvidence(e.getKey(),strongest,reliable,supporting.stream().allMatch(Activation::groupOnly));
        }).toList();
    }
    private static Fit fit(ProgramGoal goal,ExerciseCategory category){
        boolean strength=category==ExerciseCategory.STRENGTH||category==ExerciseCategory.CORE;
        // Cardio uses dedicated blocks; sport-specific activity needs a separately reviewed policy.
        return switch(goal){
            case GENERAL_STRENGTH,HYPERTROPHY->strength?Fit.MAIN:category==ExerciseCategory.MOBILITY?Fit.SUPPORT:Fit.OUTSIDE;
            case GENERAL_FITNESS,CONDITIONING->strength?Fit.MAIN:category==ExerciseCategory.MOBILITY?Fit.SUPPORT:Fit.OUTSIDE;
            case AEROBIC_ENDURANCE->strength||category==ExerciseCategory.MOBILITY?Fit.SUPPORT:Fit.OUTSIDE;
            case MOBILITY->category==ExerciseCategory.MOBILITY?Fit.MAIN:Fit.OUTSIDE;
        };
    }
    private static int priority(Candidate c,MuscleGroup g){
        return c.groups().stream().filter(e->e.group()==g&&e.reliable()).mapToInt(e->e.role()==MuscleRole.PRIMARY?2:1).max().orElse(0);
    }
    private static int compare(Candidate a,Candidate b,List<MuscleGroup> priorities){
        int cmp=a.focusFit().compareTo(b.focusFit());if(cmp!=0)return cmp;
        for(var g:priorities){cmp=Integer.compare(priority(b,g),priority(a,g));if(cmp!=0)return cmp;}
        cmp=Boolean.compare(a.reasons().contains(Reason.OTHER_MAPPING_UNCERTAIN),b.reasons().contains(Reason.OTHER_MAPPING_UNCERTAIN));
        if(cmp!=0)return cmp;
        return a.code().compareTo(b.code());
    }
}
