package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis;
import com.gabri.fitcoreapi.workout.service.WeeklyRecoveryAnalysis;
import com.gabri.fitcoreapi.workout.service.SessionDurationEstimator;
import java.time.LocalDate;
import java.util.*;

/** Evidence registry and policy boundary. No numerical individual prescription or release authorization. */
public final class PersonalTrainingPolicy {
    private PersonalTrainingPolicy(){}
    public static final String VERSION="personal-training-policy-v1";
    public static final LocalDate EVIDENCE_REVIEW_DATE=LocalDate.of(2026,12,7);
    public enum ReviewStatus { INTERNAL_REVIEW_REQUIRED }
    public enum SourceId { ACSM_2026, PELLAND_2026, CURRIER_2023, ROBINSON_2024, SINGER_2024,
        SCHUMANN_2022, WHO_2020, STATIC_STRETCHING_2025 }
    public enum Topic { VOLUME, INDIRECT_SETS, LOAD, FREQUENCY, EFFORT, REST, CONCURRENT_TRAINING,
        AEROBIC_HEALTH, MOBILITY, PROGRESSION, TIME_ESTIMATION }
    public enum Basis { RESEARCH_SYNTHESIS, ENGINEERING_CONSTRAINT }
    public enum BenchmarkUnit { SETS_PER_WEEK, SESSIONS_PER_WEEK, PERCENT_1RM, MINUTES_PER_WEEK, DAYS_PER_WEEK }
    public enum BenchmarkScope { HYPERTROPHY_RESEARCH, STRENGTH_RESEARCH, POPULATION_HEALTH_MODERATE,
        POPULATION_HEALTH_VIGOROUS, POPULATION_HEALTH_STRENGTH }
    public enum RuleId { VOLUME_DIMINISHING_RETURNS, SEPARATE_DIRECT_INDIRECT, STRENGTH_LOAD_SPECIFICITY,
        FREQUENCY_DISTRIBUTES_DOSE, NO_MANDATORY_FAILURE, RIR_UNCERTAINTY, REST_PRESERVE_PERFORMANCE,
        CARDIO_SEPARATE_DOSE, CONCURRENT_REVIEW_NOT_PROHIBITION, HEALTH_REFERENCE_NOT_STARTING_DOSE,
        MOBILITY_MODALITY_SPECIFIC, PROGRESSIVE_NOT_AUTOMATIC, NO_INFERRED_LOAD,
        EXPERIENCE_NOT_RECOVERY_CAPACITY, HARD_CONSTRAINTS_BEFORE_PREFERENCES, ESTIMATE_NOT_MEASUREMENT }
    public record Source(SourceId id,int publicationYear,String url,String population,String limitation){}
    public record Rule(RuleId id,Topic topic,Basis basis,List<SourceId> sources,String interpretation,String boundary){
        public Rule{sources=List.copyOf(sources);}
    }
    /** Population or research reference only. Null upper bound is not an unlimited prescription. */
    public record Benchmark(BenchmarkScope scope,BenchmarkUnit unit,int lower,Integer upper,SourceId source,
                            String interpretation,boolean individualPrescription){}
    public record FocusPolicy(ProgramGoal focus,List<RuleId> rules,boolean resistanceMain,boolean cardioMain,boolean mobilityMain){
        public FocusPolicy{rules=List.copyOf(rules);}
    }
    public record ProfilePolicy(String policyVersion,ReviewStatus reviewStatus,ExperienceLevel experience,
            FocusPolicy focus,List<Rule> applicableRules,String doseAccountingVersion,double indirectSeriesWeight,
            String recoveryVersion,String durationVersion,boolean numericalDoseDefined,boolean canGenerate,boolean canSave){
        public ProfilePolicy{applicableRules=List.copyOf(applicableRules);}
    }
    private static final List<Source> SOURCES=List.of(
        new Source(SourceId.ACSM_2026,2026,"https://doi.org/10.1249/MSS.0000000000003897","Healthy adults, overview of reviews","Group averages; not individualized optimum, minimum or ceiling."),
        new Source(SourceId.PELLAND_2026,2026,"https://doi.org/10.1007/s40279-025-02344-w","67 studies, 2058 participants; predominantly young men","Meta-regression; specificity to measured outcome is not identical to anatomical catalogue roles."),
        new Source(SourceId.CURRIER_2023,2023,"https://pubmed.ncbi.nlm.nih.gov/37414459/","Healthy adults, resistance training trials","Network comparisons cannot identify one best prescription for every individual."),
        new Source(SourceId.ROBINSON_2024,2024,"https://pubmed.ncbi.nlm.nih.gov/38970765/","Resistance training interventions","Estimated RIR; exact dose-response uncertain."),
        new Source(SourceId.SINGER_2024,2024,"https://doi.org/10.3389/fspor.2024.1429789","Healthy adults, rest interval trials","Uncertain effect magnitudes; no universal optimal rest."),
        new Source(SourceId.SCHUMANN_2022,2022,"https://pubmed.ncbi.nlm.nih.gov/34757594/","Healthy adults, supervised concurrent training","Average compatibility does not eliminate individual fatigue or power tradeoffs."),
        new Source(SourceId.WHO_2020,2020,"https://www.who.int/europe/news-room/fact-sheets/item/physical-activity","Adult population health guidance","Weekly total activity, not a mandatory initial programmed dose."),
        new Source(SourceId.STATIC_STRETCHING_2025,2025,"https://pubmed.ncbi.nlm.nih.gov/39614059/","Adults, static stretching trials","Do not transfer static stretch dose to dynamic mobility or rehabilitation.")
    );
    private static Rule research(RuleId id,Topic t,String interpretation,String boundary,SourceId... sources){
        return new Rule(id,t,Basis.RESEARCH_SYNTHESIS,List.of(sources),interpretation,boundary);
    }
    private static Rule engineering(RuleId id,Topic t,String interpretation,String boundary,SourceId... sources){
        return new Rule(id,t,Basis.ENGINEERING_CONSTRAINT,List.of(sources),interpretation,boundary);
    }
    private static final List<Rule> RULES=List.of(
        research(RuleId.VOLUME_DIMINISHING_RETURNS,Topic.VOLUME,"Higher resistance volume can enhance adaptation with diminishing marginal returns.","No universal minimum, maximum, or automatic escalation by experience.",SourceId.ACSM_2026,SourceId.PELLAND_2026),
        engineering(RuleId.SEPARATE_DIRECT_INDIRECT,Topic.INDIRECT_SETS,"Preserve primary and secondary exposure separately; optional fractional estimate uses existing weekly-dose-v2.","Half a secondary set is a heuristic, not measured stimulus; never sum muscle totals as session sets.",SourceId.PELLAND_2026),
        research(RuleId.STRENGTH_LOAD_SPECIFICITY,Topic.LOAD,"Heavier relative loads favor maximal strength; hypertrophy occurs over a broad loading range.","Do not require a heavy load for novices or infer kilograms from age, weight or experience.",SourceId.ACSM_2026,SourceId.CURRIER_2023),
        research(RuleId.FREQUENCY_DISTRIBUTES_DOSE,Topic.FREQUENCY,"Frequency can distribute weekly work; strength and hypertrophy have different frequency relationships.","No universal mandatory recovery gap or frequency optimum.",SourceId.ACSM_2026,SourceId.PELLAND_2026),
        research(RuleId.NO_MANDATORY_FAILURE,Topic.EFFORT,"Training to momentary failure is not required for benefit.","No mandatory failure, forced reps or maximum tests.",SourceId.ACSM_2026,SourceId.ROBINSON_2024),
        research(RuleId.RIR_UNCERTAINTY,Topic.EFFORT,"Proximity to failure may matter for hypertrophy; estimated RIR has uncertainty.","No exact individual optimum; time targets and cardio do not inherit resistance RIR.",SourceId.ROBINSON_2024,SourceId.ACSM_2026),
        research(RuleId.REST_PRESERVE_PERFORMANCE,Topic.REST,"Rest should allow quality work; evidence suggests a small benefit of longer versus very short rest for hypertrophy.","Do not force a universal duration or confuse disabled timer with zero rest.",SourceId.SINGER_2024),
        engineering(RuleId.CARDIO_SEPARATE_DOSE,Topic.AEROBIC_HEALTH,"Track cardio duration and intensity separately from resistance series and mobility.","No conversion of minutes into hypertrophy sets.",SourceId.WHO_2020),
        research(RuleId.CONCURRENT_REVIEW_NOT_PROHIBITION,Topic.CONCURRENT_TRAINING,"Concurrent aerobic and resistance work generally permits strength and hypertrophy gains.","Consider local fatigue, scheduling and explosive-strength tradeoffs without blanket incompatibility.",SourceId.SCHUMANN_2022),
        research(RuleId.HEALTH_REFERENCE_NOT_STARTING_DOSE,Topic.AEROBIC_HEALTH,"Population health references describe weekly activity goals.","Unknown activity outside FitCore; not an initial individual dose, compliance score or guarantee.",SourceId.WHO_2020),
        research(RuleId.MOBILITY_MODALITY_SPECIFIC,Topic.MOBILITY,"Static stretching evidence is specific to flexibility outcomes and protocol.","Do not infer static-stretch dose for dynamic mobility; no rehabilitation prescriptions.",SourceId.STATIC_STRETCHING_2025),
        engineering(RuleId.PROGRESSIVE_NOT_AUTOMATIC,Topic.PROGRESSION,"Progression needs observed performance and tolerability; initial plan is a proposal.","No automatic overload based on elapsed time or calendar alone.",SourceId.ACSM_2026),
        engineering(RuleId.NO_INFERRED_LOAD,Topic.LOAD,"Preserve unknown loads; eventual targets may use repetitions and effort.","No fabricated 1RM, kilograms, tonnage or repetitions completed."),
        engineering(RuleId.EXPERIENCE_NOT_RECOVERY_CAPACITY,Topic.VOLUME,"Self-declared experience informs starting complexity, not measured recovery.","Do not assume higher tolerated volume solely from advanced label."),
        engineering(RuleId.HARD_CONSTRAINTS_BEFORE_PREFERENCES,Topic.FREQUENCY,"Confirmed inventory, exclusions, scope and availability take precedence over ranking.","Report infeasibility instead of silently relaxing constraints."),
        engineering(RuleId.ESTIMATE_NOT_MEASUREMENT,Topic.TIME_ESTIMATION,"Reuse versioned duration estimation with ranges and explicit assumptions.","Do not compress recovery or count queue/warm-up as measured time.")
    );
    private static final List<Benchmark> BENCHMARKS=List.of(
        new Benchmark(BenchmarkScope.HYPERTROPHY_RESEARCH,BenchmarkUnit.SETS_PER_WEEK,10,null,SourceId.ACSM_2026,"Higher-volume research reference; not minimum effective or mandatory individual dose.",false),
        new Benchmark(BenchmarkScope.STRENGTH_RESEARCH,BenchmarkUnit.SESSIONS_PER_WEEK,2,null,SourceId.ACSM_2026,"Frequency associated with enhanced strength; not a hard feasibility gate.",false),
        new Benchmark(BenchmarkScope.STRENGTH_RESEARCH,BenchmarkUnit.PERCENT_1RM,80,null,SourceId.ACSM_2026,"Heavier load research reference; not a requested load or maximum-test requirement.",false),
        new Benchmark(BenchmarkScope.POPULATION_HEALTH_MODERATE,BenchmarkUnit.MINUTES_PER_WEEK,150,300,SourceId.WHO_2020,"Alternative to vigorous or equivalent mixed total weekly activity.",false),
        new Benchmark(BenchmarkScope.POPULATION_HEALTH_VIGOROUS,BenchmarkUnit.MINUTES_PER_WEEK,75,150,SourceId.WHO_2020,"Alternative to moderate or equivalent mixed total weekly activity.",false),
        new Benchmark(BenchmarkScope.POPULATION_HEALTH_STRENGTH,BenchmarkUnit.DAYS_PER_WEEK,2,null,SourceId.WHO_2020,"Major muscle groups in population guidance, not a generator minimum.",false)
    );
    public static List<Source> sources(){return SOURCES;}
    public static List<Rule> rules(){return RULES;}
    public static List<Benchmark> researchReferences(){return BENCHMARKS;}
    public static ProfilePolicy forProfile(ProgramGoal focus,ExperienceLevel experience){
        Objects.requireNonNull(focus);Objects.requireNonNull(experience);
        var ids=EnumSet.of(RuleId.PROGRESSIVE_NOT_AUTOMATIC,RuleId.EXPERIENCE_NOT_RECOVERY_CAPACITY,
                RuleId.HARD_CONSTRAINTS_BEFORE_PREFERENCES,RuleId.ESTIMATE_NOT_MEASUREMENT);
        boolean resistance=switch(focus){case GENERAL_STRENGTH,HYPERTROPHY,GENERAL_FITNESS,CONDITIONING->true;default->false;};
        boolean cardio=switch(focus){case AEROBIC_ENDURANCE,GENERAL_FITNESS,CONDITIONING->true;default->false;};
        boolean mobility=focus==ProgramGoal.MOBILITY;
        // Aerobic programs can also contain resistance support; mobility-only does not inherit load/RIR.
        if(!mobility)ids.addAll(EnumSet.of(RuleId.VOLUME_DIMINISHING_RETURNS,RuleId.SEPARATE_DIRECT_INDIRECT,
                RuleId.STRENGTH_LOAD_SPECIFICITY,RuleId.FREQUENCY_DISTRIBUTES_DOSE,RuleId.NO_MANDATORY_FAILURE,
                RuleId.RIR_UNCERTAINTY,RuleId.REST_PRESERVE_PERFORMANCE,RuleId.NO_INFERRED_LOAD,
                RuleId.CARDIO_SEPARATE_DOSE,RuleId.CONCURRENT_REVIEW_NOT_PROHIBITION,RuleId.HEALTH_REFERENCE_NOT_STARTING_DOSE));
        ids.add(RuleId.MOBILITY_MODALITY_SPECIFIC);
        return new ProfilePolicy(VERSION,ReviewStatus.INTERNAL_REVIEW_REQUIRED,experience,
                new FocusPolicy(focus,List.copyOf(ids),resistance,cardio,mobility),
                RULES.stream().filter(r->ids.contains(r.id())).toList(),WeeklyTrainingAnalysis.POLICY_VERSION,
                WeeklyTrainingAnalysis.SECONDARY_WEIGHT,WeeklyRecoveryAnalysis.POLICY_VERSION,
                SessionDurationEstimator.POLICY_VERSION,false,false,false);
    }
}
