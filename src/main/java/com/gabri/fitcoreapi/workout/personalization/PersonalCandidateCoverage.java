package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.ExerciseCategory;
import com.gabri.fitcoreapi.exercise.domain.MovementPattern;
import java.util.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalExerciseSelection.*;

/** Counts candidate options and distinct base exercises, never series or training dose. */
public final class PersonalCandidateCoverage {
    private PersonalCandidateCoverage(){}
    public static final String POLICY_VERSION="personal-candidate-coverage-v1";
    public record PatternCoverage(ExerciseCategory category,MovementPattern pattern,int eligibleVariants,
            int distinctBaseExercises,int mainVariants,int reviewRequiredVariants,int blockedVariants,List<String> baseExerciseCodes){
        public PatternCoverage{baseExerciseCodes=List.copyOf(baseExerciseCodes);}
    }
    public record RedundancyGroup(ExerciseCategory category,MovementPattern pattern,List<String> baseExerciseCodes,List<String> variantCodes){
        public RedundancyGroup{baseExerciseCodes=List.copyOf(baseExerciseCodes);variantCodes=List.copyOf(variantCodes);}
    }
    public record Report(String policyVersion,List<PatternCoverage> patterns,List<RedundancyGroup> potentialOverlapGroups,
            List<MovementPattern> patternsWithoutEligibleResistanceCandidate,boolean doseCoverageEstablished){
        public Report{patterns=List.copyOf(patterns);potentialOverlapGroups=List.copyOf(potentialOverlapGroups);
            patternsWithoutEligibleResistanceCandidate=List.copyOf(patternsWithoutEligibleResistanceCandidate);}
    }
    public static Report inspect(PersonalExerciseSelection.Report pool){
        var rows=new ArrayList<Candidate>(pool.rankedCandidates());rows.addAll(pool.reviewedNonEligible());
        var patterns=new ArrayList<PatternCoverage>();var overlaps=new ArrayList<RedundancyGroup>();
        for(var category:ExerciseCategory.values())for(var pattern:MovementPattern.values()){
            var group=rows.stream().filter(c->c.category()==category&&c.pattern()==pattern).toList();
            if(group.isEmpty())continue;
            var eligible=group.stream().filter(c->c.status()==Status.ELIGIBLE).toList();
            var bases=eligible.stream().map(Candidate::exerciseCode).distinct().sorted().toList();
            patterns.add(new PatternCoverage(category,pattern,eligible.size(),bases.size(),
                (int)eligible.stream().filter(c->c.focusFit()==Fit.MAIN).count(),
                (int)group.stream().filter(c->c.status()==Status.REVIEW_REQUIRED).count(),
                (int)group.stream().filter(c->c.status()==Status.BLOCKED).count(),bases));
            if(eligible.size()>1)overlaps.add(new RedundancyGroup(category,pattern,bases,
                    eligible.stream().map(Candidate::code).sorted().toList()));
        }
        // Diagnostic reference list only: not every program needs every pattern.
        var reference=List.of(MovementPattern.HORIZONTAL_PUSH,MovementPattern.VERTICAL_PUSH,MovementPattern.HORIZONTAL_PULL,
                MovementPattern.VERTICAL_PULL,MovementPattern.SQUAT,MovementPattern.HIP_HINGE,MovementPattern.LUNGE,
                MovementPattern.HIP_EXTENSION,MovementPattern.KNEE_FLEXION,MovementPattern.ANKLE_PLANTAR_FLEXION,
                MovementPattern.ANTI_EXTENSION);
        var missing=reference.stream().filter(m->patterns.stream().noneMatch(r->r.pattern()==m&&r.eligibleVariants()>0
                &&(r.category()==ExerciseCategory.STRENGTH||r.category()==ExerciseCategory.CORE))).toList();
        return new Report(POLICY_VERSION,patterns,overlaps,missing,false);
    }
}
