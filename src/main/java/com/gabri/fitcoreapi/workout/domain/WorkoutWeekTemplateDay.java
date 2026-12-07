package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.*;
import java.util.Objects;

/** One occurrence of an exact daily definition; repeated references are intentional. */
@Entity
@Table(name = "workout_week_template_days", uniqueConstraints =
        @UniqueConstraint(columnNames = {"week_template_id", "day_index"}))
public class WorkoutWeekTemplateDay extends BaseEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "week_template_id", nullable = false, updatable = false)
    private WorkoutWeekTemplate weekTemplate;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "day_template_id", nullable = false, updatable = false)
    private WorkoutDayTemplate dayTemplate;
    @Column(name = "day_index", nullable = false, updatable = false)
    private int dayIndex;
    @Column(length = 120, updatable = false)
    private String label;

    protected WorkoutWeekTemplateDay() {}

    WorkoutWeekTemplateDay(WorkoutWeekTemplate weekTemplate, int dayIndex,
            WorkoutDayTemplate dayTemplate, String label) {
        this.weekTemplate = Objects.requireNonNull(weekTemplate);
        this.dayTemplate = Objects.requireNonNull(dayTemplate);
        if (dayIndex < 1 || dayIndex > WorkoutWeekTemplate.CYCLE_DAYS)
            throw new IllegalArgumentException("Week position must be 1–7");
        this.dayIndex = dayIndex;
        this.label = WorkoutDayTemplate.optionalText(label, 120);
    }

    public int getDayIndex() { return dayIndex; }
    public WorkoutDayTemplate getDayTemplate() { return dayTemplate; }
    public String getLabel() { return label; }
    public boolean isRest() { return dayTemplate.getDayType() == WorkoutDayType.REST; }
}
