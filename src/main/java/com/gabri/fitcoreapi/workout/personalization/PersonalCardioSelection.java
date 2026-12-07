package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.workout.domain.BeginnerTemplateRequirements;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal;
import java.util.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalExerciseSelection.Fit;
import static com.gabri.fitcoreapi.workout.personalization.PersonalExerciseSelection.Status;

/** Separate modality pool. No duration, pace, intensity or physiological clearance. */
public final class PersonalCardioSelection {
    private PersonalCardioSelection(){}
    public static final String POLICY_VERSION="personal-cardio-selection-v1";
    public enum Reason { MODALITY_EXCLUSIONS_UNCONFIRMED, USER_EXCLUDED_MODALITY, UNRESOLVED_LEGACY_CARDIO_EXCLUSION,
        MISSING_CAPABILITIES, OUTSIDE_FOCUS, MODALITY_POLICY_REVIEW }
    public record Candidate(Modality modality,Status status,Fit focusFit,Set<TemplateCapability> requirements,
            List<TemplateCapability> missing,List<Reason> reasons){
        public Candidate{requirements=Collections.unmodifiableSet(new TreeSet<>(requirements));missing=List.copyOf(missing);reasons=List.copyOf(reasons);}
    }
    public record Report(String policyVersion,boolean exclusionsConfirmed,List<String> unresolvedLegacyExclusions,
            List<Candidate> candidates,boolean mainCardioCandidateAvailable,boolean completeProgrammeEstablished){
        public Report{unresolvedLegacyExclusions=List.copyOf(unresolvedLegacyExclusions);candidates=List.copyOf(candidates);}
    }
    public static Report inspect(PersonalPlanningContext context,Set<Modality> excluded,List<String> unresolved){
        if(!PersonalPlanningReadiness.inspect(context).inputReady())throw new IllegalArgumentException("Complete planning context required");
        var focus=context.goal().trainingFocus();
        Fit fit=switch(focus){
            case AEROBIC_ENDURANCE->Fit.MAIN;
            case GENERAL_FITNESS,CONDITIONING,GENERAL_STRENGTH,HYPERTROPHY->Fit.SUPPORT;
            case MOBILITY->Fit.OUTSIDE;
        };
        var rows=new ArrayList<Candidate>();
        for(var modality:Modality.values()){
            var req=BeginnerTemplateRequirements.forCardio(modality);
            var missing=req.stream().filter(c->!context.inventory().contains(c)).sorted().toList();
            var reasons=EnumSet.noneOf(Reason.class);
            if(excluded==null)reasons.add(Reason.MODALITY_EXCLUSIONS_UNCONFIRMED);
            else if(excluded.contains(modality))reasons.add(Reason.USER_EXCLUDED_MODALITY);
            if(!unresolved.isEmpty())reasons.add(Reason.UNRESOLVED_LEGACY_CARDIO_EXCLUSION);
            if(!missing.isEmpty())reasons.add(Reason.MISSING_CAPABILITIES);
            if(fit==Fit.OUTSIDE)reasons.add(Reason.OUTSIDE_FOCUS);
            // V50 reviewed library contains walking and stationary cycling only.
            if(modality!=Modality.WALK&&modality!=Modality.STATIONARY_BIKE)reasons.add(Reason.MODALITY_POLICY_REVIEW);
            boolean hard=reasons.contains(Reason.USER_EXCLUDED_MODALITY)||reasons.contains(Reason.MISSING_CAPABILITIES)||reasons.contains(Reason.OUTSIDE_FOCUS);
            var status=hard?Status.BLOCKED:reasons.isEmpty()?Status.ELIGIBLE:Status.REVIEW_REQUIRED;
            rows.add(new Candidate(modality,status,fit,req,missing,List.copyOf(reasons)));
        }
        return new Report(POLICY_VERSION,excluded!=null,unresolved.stream().distinct().sorted().toList(),rows,
                rows.stream().anyMatch(c->c.status()==Status.ELIGIBLE&&c.focusFit()==Fit.MAIN),false);
    }
}
