package com.gabri.fitcoreapi.workout.personalization;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalCardioMobilityService {
    private final PersonalWeeklyStructureService weekly;
    public PersonalCardioMobilityService(PersonalWeeklyStructureService weekly){this.weekly=weekly;}
    public record Result(PersonalWeeklyStructureService.Result input,PersonalCardioMobilityPolicy.Report modalities,
                         PersonalMixedStructurePolicy.Report mixedStructures,boolean canGenerate,boolean canSave){}
    public Result inspect(Long userId,PersonalPlanningContextService.Request request){
        var input=weekly.inspect(userId,request);
        if(input.structures()==null)return new Result(input,null,null,false,false);
        var v=input.input().volume();var c=v.candidates();var ctx=c.assessment().context();
        var options=PersonalCardioMobilityPolicy.inspect(ctx,c.selection(),c.cardio());
        return new Result(input,options,PersonalMixedStructurePolicy.inspect(ctx,v.volume(),input.structures(),options),false,false);
    }
}
