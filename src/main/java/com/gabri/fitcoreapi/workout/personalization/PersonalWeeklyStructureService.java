package com.gabri.fitcoreapi.workout.personalization;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalWeeklyStructureService {
    private final PersonalPrescriptionService prescriptions;
    public PersonalWeeklyStructureService(PersonalPrescriptionService prescriptions){this.prescriptions=prescriptions;}
    public record Result(PersonalPrescriptionService.Result input,PersonalWeeklyStructurePolicy.Report structures,
                         boolean canGenerate,boolean canSave){}
    public Result inspect(Long userId,PersonalPlanningContextService.Request request){
        var input=prescriptions.inspect(userId,request);
        if(input.prescriptions()==null)return new Result(input,null,false,false);
        var v=input.volume();var c=v.candidates();
        return new Result(input,PersonalWeeklyStructurePolicy.inspect(c.assessment().context(),c.selection(),v.volume(),input.prescriptions()),false,false);
    }
}
