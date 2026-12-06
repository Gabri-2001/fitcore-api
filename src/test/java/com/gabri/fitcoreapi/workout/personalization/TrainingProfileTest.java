package com.gabri.fitcoreapi.workout.personalization;

import org.junit.jupiter.api.Test;
import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import com.gabri.fitcoreapi.common.exception.BusinessRuleException;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;
import static com.gabri.fitcoreapi.workout.personalization.TrainingProfileController.*;

class TrainingProfileTest {
    @Test void preservesUnknownVersusConfirmedEmpty(){
        var user=new User("Test","profile@test.invalid",25,null,null);
        var unknown=new TrainingProfile.Snapshot(null,null,null,null,null,null);
        var empty=new TrainingProfile.Snapshot(null,null,ScopeDeclaration.NOT_ANSWERED,
                new Availability(Set.of(),Map.of(),null),Set.of(),Set.of());
        assertEquals(unknown,new TrainingProfile(user,1,unknown).snapshot());
        assertEquals(empty,new TrainingProfile(user,2,empty).snapshot());
        assertNotEquals(unknown,empty);
    }
    @Test void experienceAndGuidanceIndependentAndCollectionsImmutable(){
        var caps=new HashSet<>(Set.of(TemplateCapability.FLOOR_SPACE));
        var s=new TrainingProfile.Snapshot(ExperienceLevel.ADVANCED,GuidancePreference.GUIDED,
                ScopeDeclaration.PROFESSIONAL_REVIEW_NEEDED,new Availability(Set.of(1,4),Map.of(1,30),90),caps,Set.of());
        caps.clear();
        assertEquals(Set.of(TemplateCapability.FLOOR_SPACE),s.inventory());
        assertThrows(UnsupportedOperationException.class,()->s.inventory().clear());
        assertEquals(s,new TrainingProfile(new User("Test","profile@test.invalid",25,null,null),1,s).snapshot());
    }
    @Test void rejectsDuplicateEntriesAndInvalidBudgets(){
        for(var a:List.of(new AvailabilityRequest(List.of(1,1),null,null),
                new AvailabilityRequest(List.of(1),List.of(new SessionBudget(2,30)),null),
                new AvailabilityRequest(null,List.of(new SessionBudget(1,30)),null),
                new AvailabilityRequest(List.of(1),List.of(new SessionBudget(1,0)),null),
                new AvailabilityRequest(List.of(1),List.of(new SessionBudget(1,30),new SessionBudget(1,40)),null))){
            assertThrows(BusinessRuleException.class,()->snapshot(new ProfileRequest(null,null,null,a,null,null)));
        }
        assertThrows(BusinessRuleException.class,()->snapshot(new ProfileRequest(null,null,null,null,
                List.of(TemplateCapability.WALL,TemplateCapability.WALL),null)));
    }
}
