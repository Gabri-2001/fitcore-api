package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import com.gabri.fitcoreapi.user.domain.User;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "workout_plans")
public class WorkoutPlan extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "plan_group_id", nullable = false, updatable = false)
    private UUID planGroupId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false)
    private Integer version;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name="source_week_template_code",length=120,updatable=false)
    private String sourceWeekTemplateCode;
    @Column(name="source_week_template_version",updatable=false)
    private Integer sourceWeekTemplateVersion;
    @Column(name="cycle_anchor_date",updatable=false)
    private LocalDate cycleAnchorDate;

    public String getSourceWeekTemplateCode(){return sourceWeekTemplateCode;}
    public Integer getSourceWeekTemplateVersion(){return sourceWeekTemplateVersion;}
    public LocalDate getCycleAnchorDate(){return cycleAnchorDate;}
    public boolean isWeeklyScheduled(){return cycleAnchorDate!=null;}

    /** Historical origin and relative calendar anchor, fixed for this plan version. */
    public void recordWeeklyOrigin(String code,Integer version,LocalDate anchor){
        if(getId()!=null||isWeeklyScheduled()||!workoutDays.isEmpty())
            throw new IllegalStateException("Weekly origin must be assigned before adding days to a new plan");
        if(code==null||code.isBlank()||code.length()>120||version==null||version<1||anchor==null)
            throw new IllegalArgumentException("Invalid weekly origin");
        sourceWeekTemplateCode=code;sourceWeekTemplateVersion=version;cycleAnchorDate=anchor;
    }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_plan_id")
    private WorkoutPlan previousPlan;

    @OneToMany(mappedBy = "workoutPlan", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutDay> workoutDays = new ArrayList<>();

    protected WorkoutPlan() {
    }

    public WorkoutPlan(
            UUID planGroupId,
            String name,
            String description,
            Integer version,
            boolean active,
            LocalDate startDate,
            LocalDate endDate
    ) {
        this.planGroupId = planGroupId;
        this.name = name;
        this.description = description;
        this.version = version;
        this.active = active;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public void setPreviousPlan(WorkoutPlan previousPlan) {
        this.previousPlan = previousPlan;
    }

    public void addWorkoutDay(WorkoutDay workoutDay) {
        java.util.Objects.requireNonNull(workoutDay);
        Integer position=workoutDay.getWeekPosition();
        if(isWeeklyScheduled()!=(position!=null))
            throw new IllegalArgumentException("Weekly positions must match the plan schedule");
        if(position!=null&&(workoutDay.getDayType()==WorkoutDayType.REST||
                workoutDays.stream().anyMatch(d->position.equals(d.getWeekPosition()))))
            throw new IllegalArgumentException("Weekly position must be unique and active");
        workoutDays.add(workoutDay);
        workoutDay.setWorkoutPlan(this);
    }

    public User getUser() {
        return user;
    }

    public UUID getPlanGroupId() {
        return planGroupId;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Integer getVersion() {
        return version;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public WorkoutPlan getPreviousPlan() {
        return previousPlan;
    }

    public List<WorkoutDay> getWorkoutDays() {
        return workoutDays;
    }

    public void deactivate(LocalDate endDate) {
        this.active = false;
        this.endDate = endDate;
    }
}
