package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.util.List;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalTimeFitService {
    private final PersonalCardioMobilityService modalities;
    public PersonalTimeFitService(PersonalCardioMobilityService modalities){this.modalities=modalities;}
    public record Request(PersonalPlanningContextService.Request context,String family,List<PersonalTimeFitPolicy.DayChoice> days){
        public Request{if(days!=null)days=List.copyOf(days);}
    }
    public record Result(PersonalCardioMobilityService.Result input,PersonalTimeFitPolicy.Report timeFit,boolean canGenerate,boolean canSave){}
    public Result inspect(Long userId,Request request){
        if(request==null||request.context()==null||request.family()==null||request.days()==null)
            throw new BusinessRuleException("Context, family and days required");
        var input=modalities.inspect(userId,request.context());
        if(input.modalities()==null)return new Result(input,null,false,false);
        var pres=input.input().input();var vol=pres.volume();var c=vol.candidates();
        try{
            return new Result(input,PersonalTimeFitPolicy.inspect(c.assessment().context(),c.selection(),vol.volume(),pres.prescriptions(),
                    input.input().structures(),input.modalities(),input.mixedStructures(),request.family(),request.days()),false,false);
        }catch(IllegalArgumentException ex){throw new BusinessRuleException(ex.getMessage());}
    }
}
