package com.gabri.fitcoreapi.workout.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.ArrayList;
import java.util.List;

public class CreateWorkoutDayRequest {
    @NotBlank
    private String name;
    @NotNull @Min(1)
    private Integer dayOrder;
    @NotNull
    private WorkoutDayType dayType;
    // Null means a legacy client: respect the historically selected dayType.
    private Boolean dayTypeManual;
    private Integer weekPosition;
    public Integer getWeekPosition(){return weekPosition;}

    @Valid
    private List<CreateWorkoutExerciseRequest> exercises = new ArrayList<>();

    // Null means the client does not understand cardio; empty means explicitly no blocks.
    @Valid
    private List<@NotNull CreateWorkoutDayCardioBlockRequest> cardioBlocks;

    public boolean hasExplicitCardioBlocks() { return cardioBlocks != null; }
    public List<CreateWorkoutDayCardioBlockRequest> getCardioBlocks() {
        return cardioBlocks == null ? List.of() : cardioBlocks;
    }

    // Missing/null means an older client cannot preserve circuit structure.
    @Valid
    private List<@NotNull CreateWorkoutDayCircuitRequest> circuits;

    public boolean hasExplicitCircuits() { return circuits != null; }
    public List<CreateWorkoutDayCircuitRequest> getCircuits() {
        return circuits == null ? List.of() : circuits;
    }

    // The server copies origin only from an owned day in the plan being revised.
    private Long sourceDayId;
    @com.fasterxml.jackson.annotation.JsonProperty("preservesTemplateMetadata")
    private Boolean preservesTemplateMetadata;
    public Long getSourceDayId(){return sourceDayId;}
    public boolean preservesTemplateMetadata(){return Boolean.TRUE.equals(preservesTemplateMetadata);}

    @Valid
    private TemplateImportRequest templateImport;
    public TemplateImportRequest getTemplateImport(){return templateImport;}

    public CreateWorkoutDayRequest() {
    }

    public String getName() { return name; }
    public Integer getDayOrder() { return dayOrder; }
    public WorkoutDayType getDayType() { return dayType; }
    public boolean isDayTypeManual() { return dayTypeManual == null || dayTypeManual; }
    public List<CreateWorkoutExerciseRequest> getExercises() { return exercises == null ? List.of() : exercises; }
}
