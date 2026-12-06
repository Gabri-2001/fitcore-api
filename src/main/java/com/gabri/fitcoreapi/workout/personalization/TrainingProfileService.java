package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.exercise.repository.ExerciseVariantRepository;
import com.gabri.fitcoreapi.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(readOnly=true)
public class TrainingProfileService {
    private final TrainingProfileRepository profiles;
    private final UserRepository users;
    private final ExerciseVariantRepository variants;
    public TrainingProfileService(TrainingProfileRepository profiles,UserRepository users,ExerciseVariantRepository variants){
        this.profiles=profiles;this.users=users;this.variants=variants;
    }
    public record Response(int version,Instant recordedAt,TrainingProfile.Snapshot profile){}
    public Response current(Long userId){
        return response(profiles.findFirstByUserIdOrderByVersionDesc(userId).orElseThrow(TrainingProfileService::missing));
    }
    public Response version(Long userId,int version){
        return response(profiles.findByUserIdAndVersion(userId,version).orElseThrow(TrainingProfileService::missing));
    }
    public List<Response> history(Long userId){
        return profiles.findByUserIdOrderByVersionDesc(userId).stream().map(TrainingProfileService::response).toList();
    }
    /** Whole snapshot replacement with optimistic version check under the shared owner lock. */
    @Transactional
    public Response save(Long userId,Integer expectedVersion,TrainingProfile.Snapshot snapshot){
        if(expectedVersion==null||expectedVersion<0||snapshot==null)
            throw new BusinessRuleException("Explicit expected profile version and snapshot required");
        var user=users.findForTemplatePlanUpdate(userId).orElseThrow(()->new ResourceNotFoundException("User not found"));
        var latest=profiles.findFirstByUserIdOrderByVersionDesc(userId).orElse(null);
        int actual=latest==null?0:latest.getVersion();
        if(actual!=expectedVersion)throw new BusinessRuleException("Training profile changed; reload the current version");
        // Preserve historical exclusion codes on repeat save, including inactive variants.
        // Never accept arbitrary free text or silently normalize a catalogue code.
        if(snapshot.excludedVariantCodes()!=null&&!snapshot.excludedVariantCodes().isEmpty()){
            var existing=variants.findByCodeIn(snapshot.excludedVariantCodes()).stream()
                    .map(v->v.getCode()).collect(java.util.stream.Collectors.toSet());
            if(!existing.containsAll(snapshot.excludedVariantCodes()))
                throw new BusinessRuleException("Unknown exercise variant exclusion");
        }
        if(latest!=null&&latest.snapshot().equals(snapshot))return response(latest);
        return response(profiles.saveAndFlush(new TrainingProfile(user,Math.addExact(actual,1),snapshot)));
    }
    private static Response response(TrainingProfile p){return new Response(p.getVersion(),p.getCreatedAt(),p.snapshot());}
    private static ResourceNotFoundException missing(){return new ResourceNotFoundException("Training profile version not found");}
}
