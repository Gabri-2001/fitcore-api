package com.gabri.fitcoreapi.workout.domain;

import com.gabri.fitcoreapi.common.model.BaseEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "workout_days")
public class WorkoutDay extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workout_plan_id", nullable = false)
    private WorkoutPlan workoutPlan;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "day_order", nullable = false)
    private Integer dayOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_type", nullable = false, length = 40)
    private WorkoutDayType dayType;

    // Legacy plans default to manual, preserving their explicitly chosen label.
    @Column(name = "day_type_manual", nullable = false)
    private boolean dayTypeManual = true;

    @OneToMany(mappedBy = "workoutDay", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutExercise> workoutExercises = new ArrayList<>();

    @OneToMany(mappedBy = "workoutDay", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutDayCardioBlock> cardioBlocks = new ArrayList<>();

    @OneToMany(mappedBy = "workoutDay", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<WorkoutDayCircuit> circuits = new ArrayList<>();

    public record OrderedStep(int order, WorkoutExercise exercise, WorkoutDayCardioBlock cardioBlock) {}
    public record ExecutionBlock(int order, List<OrderedStep> steps, WorkoutDayCircuit circuit) {
        public boolean isCircuit() { return circuit != null; }
    }

    public List<WorkoutDayCircuit> getCircuits() {
        return circuits.stream().sorted(java.util.Comparator.comparingInt(WorkoutDayCircuit::getFirstExerciseOrder)).toList();
    }

    public void addCircuit(String name,int first,int last,int rounds,int transitionRest,int roundRest,String instructions) {
        if (dayType == WorkoutDayType.REST)
            throw new IllegalArgumentException("Rest days cannot contain circuits");
        var circuit = new WorkoutDayCircuit(this,name,first,last,rounds,transitionRest,roundRest,instructions);
        if (circuits.stream().anyMatch(c -> first <= c.getLastExerciseOrder() && last >= c.getFirstExerciseOrder()))
            throw new IllegalArgumentException("Circuits cannot overlap or nest");
        validateCircuitStations(circuit);
        circuits.add(circuit);
    }

    private void validateCircuitStations(WorkoutDayCircuit circuit) {
        var stations=workoutExercises.stream().filter(e -> circuit.contains(e.getExerciseOrder())).toList();
        if (stations.size() != (long)circuit.getLastExerciseOrder()-circuit.getFirstExerciseOrder()+1 ||
                stations.stream().map(WorkoutExercise::getExerciseOrder).distinct().count()!=stations.size() ||
                cardioBlocks.stream().anyMatch(b -> circuit.contains(b.getBlockOrder())))
            throw new IllegalArgumentException("Circuit requires contiguous, unique exercise slots without cardio blocks");
        stations.forEach(e -> CircuitRules.validateStation(e.getSets(),e.getRestSeconds()));
    }

    public boolean isCircuitStation(int order) { return circuits.stream().anyMatch(c -> c.contains(order)); }

    public List<OrderedStep> getOrderedSteps() {
        var steps=new ArrayList<OrderedStep>();
        workoutExercises.forEach(e -> steps.add(new OrderedStep(e.getExerciseOrder(),e,null)));
        cardioBlocks.forEach(b -> steps.add(new OrderedStep(b.getBlockOrder(),null,b)));
        return steps.stream().sorted(java.util.Comparator.comparingInt(OrderedStep::order)).toList();
    }

    /** Grouped view for future execution; never flatten station rounds into independent exercises. */
    public List<ExecutionBlock> getExecutionBlocks() {
        circuits.forEach(this::validateCircuitStations);
        var steps=getOrderedSteps();
        var blocks=new ArrayList<ExecutionBlock>();
        for(var step:steps) {
            var circuit=getCircuits().stream().filter(c -> c.contains(step.order())).findFirst().orElse(null);
            if(circuit==null) blocks.add(new ExecutionBlock(step.order(),List.of(step),null));
            else if(step.order()==circuit.getFirstExerciseOrder())
                blocks.add(new ExecutionBlock(step.order(),steps.stream().filter(s -> circuit.contains(s.order())).toList(),circuit));
        }
        return List.copyOf(blocks);
    }

    public long getPlannedExerciseSets() {
        long count=0;
        for(var block:getExecutionBlocks()) {
            if(block.isCircuit()) count+=block.circuit().getPlannedStationSets();
            else if(block.steps().getFirst().exercise()!=null) count+=block.steps().getFirst().exercise().getSets();
        }
        return count;
    }

    public List<WorkoutDayCardioBlock> getCardioBlocks() {
        return cardioBlocks.stream().sorted(java.util.Comparator.comparingInt(WorkoutDayCardioBlock::getBlockOrder)).toList();
    }

    public void addCardioBlock(WorkoutDayCardioBlock block) {
        java.util.Objects.requireNonNull(block);
        if (dayType == WorkoutDayType.REST)
            throw new IllegalArgumentException("Un día de descanso no admite cardio planificado");
        if (isCircuitStation(block.getBlockOrder())) throw new IllegalArgumentException("Cardio cannot occupy a circuit station");
        if (cardioBlocks.stream().anyMatch(b -> b.getBlockOrder() == block.getBlockOrder())
                || workoutExercises.stream().anyMatch(e -> java.util.Objects.equals(e.getExerciseOrder(), block.getBlockOrder())))
            throw new IllegalArgumentException("La posición del cardio está duplicada");
        block.setWorkoutDay(this);
        cardioBlocks.add(block);
    }

    @Column(name="week_position",updatable=false)
    private Integer weekPosition;

    public Integer getWeekPosition(){return weekPosition;}
    /** Relative position, independent of display order; never inferred from dayOrder. */
    public void assignWeekPosition(int position){
        if(getId()!=null||workoutPlan!=null||weekPosition!=null)
            throw new IllegalStateException("Weekly position must be assigned to a fresh day");
        if(position<1||position>7||dayType==WorkoutDayType.REST)
            throw new IllegalArgumentException("Invalid active weekly position");
        weekPosition=position;
    }

    @Column(name="source_template_code",length=120)
    private String sourceTemplateCode;
    @Column(name="source_template_version")
    private Integer sourceTemplateVersion;

    public String getSourceTemplateCode() { return sourceTemplateCode; }
    public Integer getSourceTemplateVersion() { return sourceTemplateVersion; }
    /** Origin is historical provenance, not a claim that the current day still matches its source. */
    public void recordTemplateOrigin(String code,Integer version) {
        if(getId()!=null || sourceTemplateCode!=null)throw new IllegalStateException("Origin cannot be overwritten");
        if(code==null||code.isBlank()||code.length()>120||version==null||version<1)
            throw new IllegalArgumentException("Invalid template origin");
        sourceTemplateCode=code;sourceTemplateVersion=version;
    }
    public void copyTemplateOrigin(WorkoutDay source) {
        if(source.getSourceTemplateCode()!=null)recordTemplateOrigin(source.getSourceTemplateCode(),source.getSourceTemplateVersion());
    }

    protected WorkoutDay() {
    }

    public WorkoutDay(String name, Integer dayOrder, WorkoutDayType dayType) {
        this.name = name;
        this.dayOrder = dayOrder;
        this.dayType = dayType;
    }

    public void setWorkoutPlan(WorkoutPlan workoutPlan) {
        this.workoutPlan = workoutPlan;
    }

    public void addWorkoutExercise(WorkoutExercise workoutExercise) {
        if (isCircuitStation(workoutExercise.getExerciseOrder())) throw new IllegalArgumentException("Circuit station already assigned");
        if (cardioBlocks.stream().anyMatch(b -> java.util.Objects.equals(b.getBlockOrder(), workoutExercise.getExerciseOrder())))
            throw new IllegalArgumentException("La posición del ejercicio coincide con un bloque de cardio");
        workoutExercises.add(workoutExercise);
        workoutExercise.setWorkoutDay(this);
    }

    public WorkoutPlan getWorkoutPlan() {
        return workoutPlan;
    }

    public String getName() {
        return name;
    }

    public Integer getDayOrder() {
        return dayOrder;
    }

    public WorkoutDayType getDayType() {
        return dayType;
    }

    public boolean isDayTypeManual() { return dayTypeManual; }
    public void setDayTypeManual(boolean manual) { this.dayTypeManual = manual; }

    public List<WorkoutExercise> getWorkoutExercises() {
        return workoutExercises;
    }

    public void changeOrder(Integer dayOrder) {
        if (dayOrder == null || dayOrder < 1) {
            throw new IllegalArgumentException("Workout day order must be greater than zero");
        }
        this.dayOrder = dayOrder;
    }
}
