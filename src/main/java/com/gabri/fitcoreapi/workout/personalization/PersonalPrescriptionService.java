package com.gabri.fitcoreapi.workout.personalization;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalPrescriptionService {
    private final PersonalVolumeService volumes;
    public PersonalPrescriptionService(PersonalVolumeService volumes){this.volumes=volumes;}
    public record Result(PersonalVolumeService.Result volume,PersonalPrescriptionPolicy.Report prescriptions,
                         boolean canGenerate,boolean canSave){}
    public Result inspect(Long userId,PersonalPlanningContextService.Request request){
        var result=volumes.inspect(userId,request);
        if(result.volume()==null)return new Result(result,null,false,false);
        var candidates=result.candidates();
        return new Result(result,PersonalPrescriptionPolicy.inspect(candidates.assessment().context(),candidates.selection(),result.volume()),false,false);
    }
}
