package com.gabri.fitcoreapi.workout.personalization;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.util.*;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalProposalService {
    private final PersonalCardioMobilityService modalities;
    private final PersonalProposalFingerprint fingerprint;
    public PersonalProposalService(PersonalCardioMobilityService modalities,ObjectMapper mapper){
        this.modalities=modalities;this.fingerprint=new PersonalProposalFingerprint(mapper);
    }
    public record Prepared(String contractVersion,PersonalProposalModel.Provenance provenance,
            PersonalCardioMobilityService.Result input,boolean readyForExplicitDraft,boolean automaticAllocationAvailable,boolean canSave){}
    public record PreviewRequest(PersonalPlanningContextService.Request context,String expectedInputFingerprint,String family,
                                 List<PersonalTimeFitPolicy.DayChoice> days){
        public PreviewRequest{if(days!=null)days=List.copyOf(days);}
    }
    public record Preview(String proposalFingerprint,PersonalProposalModel.Draft draft,boolean canGenerate,boolean canSave){}
    private record Identity(String contractVersion,Map<String,String> policies,List<Modality> cardioExcludedModalities,
                            PersonalCardioMobilityService.Result input){}
    public Prepared prepare(Long userId,PersonalPlanningContextService.Request request){
        if(request==null)throw new BusinessRuleException("Context required");
        var input=modalities.inspect(userId,request);
        if(input.modalities()==null)return new Prepared(PersonalProposalModel.VERSION,null,input,false,false,false);
        var ctx=input.input().input().volume().candidates().assessment().context();
        var hash=fingerprint.hash(new Identity(PersonalProposalModel.VERSION,PersonalProposalModel.policies(),request.cardioExcludedModalities(),input));
        boolean skeletonAvailable=!input.input().structures().comparisons().isEmpty()||!input.mixedStructures().comparisons().isEmpty();
        return new Prepared(PersonalProposalModel.VERSION,PersonalProposalModel.provenance(ctx,hash),input,skeletonAvailable,false,false);
    }
    public Preview preview(Long userId,PreviewRequest request){
        if(request==null||request.context()==null||request.family()==null||request.days()==null||
                request.expectedInputFingerprint()==null||!request.expectedInputFingerprint().matches("[0-9a-f]{64}"))
            throw new BusinessRuleException("Prepared fingerprint, context, family and days required");
        // Prepare in the same read transaction, never trust client-supplied policy objects or doses.
        var prepared=prepare(userId,request.context());
        if(!prepared.readyForExplicitDraft()||!prepared.provenance().inputFingerprint().equals(request.expectedInputFingerprint()))
            throw new BusinessRuleException("Planning inputs changed or incomplete; prepare again");
        try{
            var draft=PersonalProposalModel.materialize(prepared.input(),prepared.provenance(),request.family(),request.days());
            return new Preview(fingerprint.hash(draft),draft,false,false);
        }catch(IllegalArgumentException ex){throw new BusinessRuleException(ex.getMessage());}
    }
}
