package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.user.domain.User;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel;
import jakarta.persistence.*;
import java.util.*;
import static com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.*;

/** Application-immutable snapshot. The highest version for an owner is the current profile. */
@Entity
@Table(name="training_profiles")
public class TrainingProfile extends BaseEntity {
    @ManyToOne(fetch=FetchType.LAZY,optional=false)
    @JoinColumn(name="user_id",nullable=false,updatable=false)
    private User user;
    @Column(name="profile_version",nullable=false,updatable=false)
    private int version;
    @Enumerated(EnumType.STRING)
    @Column(name="experience_level",length=24,updatable=false)
    private ExperienceLevel experience;
    @Enumerated(EnumType.STRING)
    @Column(name="guidance_preference",length=24,updatable=false)
    private GuidancePreference guidance;
    @Enumerated(EnumType.STRING)
    @Column(name="scope_declaration",length=48,updatable=false)
    private ScopeDeclaration scope;
    @Column(name="availability_declared",nullable=false,updatable=false)
    private boolean availabilityDeclared;
    @Column(name="positions_confirmed",nullable=false,updatable=false)
    private boolean positionsConfirmed;
    @Column(name="budgets_confirmed",nullable=false,updatable=false)
    private boolean budgetsConfirmed;
    @Column(name="weekly_minutes",updatable=false)
    private Integer weeklyMinutes;
    @ElementCollection
    @CollectionTable(name="training_profile_positions",joinColumns=@JoinColumn(name="profile_id"))
    @Column(name="day_position",nullable=false)
    private Set<Integer> positions=new HashSet<>();
    @ElementCollection
    @CollectionTable(name="training_profile_budgets",joinColumns=@JoinColumn(name="profile_id"))
    @MapKeyColumn(name="day_position")
    @Column(name="max_minutes",nullable=false)
    private Map<Integer,Integer> budgets=new HashMap<>();
    @Column(name="inventory_confirmed",nullable=false,updatable=false)
    private boolean inventoryConfirmed;
    @ElementCollection
    @CollectionTable(name="training_profile_inventory",joinColumns=@JoinColumn(name="profile_id"))
    @Enumerated(EnumType.STRING)
    @Column(name="capability",length=48,nullable=false)
    private Set<TemplateCapability> inventory=new HashSet<>();
    @Column(name="exclusions_confirmed",nullable=false,updatable=false)
    private boolean exclusionsConfirmed;
    @ElementCollection
    @CollectionTable(name="training_profile_exclusions",joinColumns=@JoinColumn(name="profile_id"))
    @Column(name="variant_code",length=200,nullable=false)
    private Set<String> exclusions=new HashSet<>();

    protected TrainingProfile(){}
    public TrainingProfile(User user,int version,Snapshot snapshot){
        this.user=Objects.requireNonNull(user);
        if(version<1)throw new IllegalArgumentException("Invalid profile version");
        this.version=version;
        Objects.requireNonNull(snapshot);
        experience=snapshot.experience();guidance=snapshot.guidance();scope=snapshot.scope();
        var a=snapshot.availability();availabilityDeclared=a!=null;
        if(a!=null){
            positionsConfirmed=a.positions()!=null;budgetsConfirmed=a.minutesByPosition()!=null;weeklyMinutes=a.weeklyMinutes();
            if(positionsConfirmed)positions.addAll(a.positions());
            if(budgetsConfirmed)budgets.putAll(a.minutesByPosition());
        }
        inventoryConfirmed=snapshot.inventory()!=null;if(inventoryConfirmed)inventory.addAll(snapshot.inventory());
        exclusionsConfirmed=snapshot.excludedVariantCodes()!=null;if(exclusionsConfirmed)exclusions.addAll(snapshot.excludedVariantCodes());
    }
    public int getVersion(){return version;}
    public Snapshot snapshot(){
        return new Snapshot(experience,guidance,scope,availabilityDeclared?new Availability(
                positionsConfirmed?Set.copyOf(positions):null,budgetsConfirmed?Map.copyOf(budgets):null,weeklyMinutes):null,
                inventoryConfirmed?Set.copyOf(inventory):null,exclusionsConfirmed?Set.copyOf(exclusions):null);
    }
    /** Explicit partial responses are allowed. No automatic defaults or medical clearance. */
    public record Snapshot(ExperienceLevel experience,GuidancePreference guidance,ScopeDeclaration scope,
            Availability availability,Set<TemplateCapability> inventory,Set<String> excludedVariantCodes) {
        public Snapshot {
            if(availability!=null&&availability.positions()==null&&availability.minutesByPosition()!=null)
                throw new IllegalArgumentException("Confirm positions before providing session budgets");
            inventory=inventory==null?null:Set.copyOf(inventory);
            excludedVariantCodes=excludedVariantCodes==null?null:Set.copyOf(excludedVariantCodes);
            if(excludedVariantCodes!=null&&(excludedVariantCodes.size()>100||excludedVariantCodes.stream()
                    .anyMatch(c->c.isBlank()||c.length()>200)))
                throw new IllegalArgumentException("Invalid excluded variant codes");
        }
    }
}
