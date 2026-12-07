package com.gabri.fitcoreapi.workout.service;

import com.gabri.fitcoreapi.common.exception.ResourceNotFoundException;
import com.gabri.fitcoreapi.exercise.domain.*;
import com.gabri.fitcoreapi.workout.domain.*;
import com.gabri.fitcoreapi.workout.repository.WorkoutDayTemplateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static com.gabri.fitcoreapi.exercise.domain.MovementPattern.*;

/**
 * Internal generation gate. Structural validity, equipment availability and
 * review warnings are distinct; this is not medical or sports certification.
 */
@Service
public class TemplateValidationService {
    private final WorkoutDayTemplateRepository repository;
    public TemplateValidationService(WorkoutDayTemplateRepository repository){this.repository=repository;}

    public enum Severity { ERROR, BLOCKER, WARNING }
    public record Issue(Severity severity,String code,Integer step,Integer option,String detail) {}
    public record Report(String code,int version,List<Issue> issues,TemplateEquipmentResolver.Resolution resolution) {
        public boolean definitionValid(){return issues.stream().noneMatch(i->i.severity()==Severity.ERROR);}
        public boolean readyForGeneration(){return definitionValid()&&resolution!=null&&resolution.fullyAvailable()
                &&issues.stream().noneMatch(i->i.severity()==Severity.BLOCKER);}
    }

    private static final Set<MovementPattern> PUSH=Set.of(HORIZONTAL_PUSH,VERTICAL_PUSH,ELBOW_EXTENSION,SHOULDER_ABDUCTION);
    private static final Set<MovementPattern> PULL=Set.of(HORIZONTAL_PULL,VERTICAL_PULL,ELBOW_FLEXION,SHOULDER_HORIZONTAL_ABDUCTION);
    private static final Set<MovementPattern> LOWER=Set.of(SQUAT,LUNGE,HIP_HINGE,HIP_EXTENSION,HIP_ABDUCTION,HIP_ADDUCTION,
            KNEE_EXTENSION,KNEE_FLEXION,ANKLE_PLANTAR_FLEXION);
    private static final Set<MovementPattern> CORE=Set.of(TRUNK_FLEXION,HIP_TRUNK_FLEXION,TRUNK_ROTATION,
            ANTI_EXTENSION,ANTI_ROTATION,ANTI_LATERAL_FLEXION);

    @Transactional(readOnly=true)
    public Report validate(String code,int version,Set<TemplateCapability> inventory){
        return validate(repository.findByCodeAndVersion(code,version)
                .orElseThrow(()->new ResourceNotFoundException("Template version not found")),inventory);
    }

    /** Validate the same aggregate used for selection, without mutating it. */
    public static Report validate(WorkoutDayTemplate t,Set<TemplateCapability> inventory){
        return validate(t,inventory,Map.of());
    }

    public static Report validate(WorkoutDayTemplate t,Set<TemplateCapability> inventory,Map<Integer,Integer> preferences){
        Objects.requireNonNull(t);
        var choices=Map.copyOf(Objects.requireNonNull(preferences));
        var available=Set.copyOf(Objects.requireNonNull(inventory,"Explicit inventory is required"));
        var issues=new ArrayList<>(validateDefinition(t));
        TemplateEquipmentResolver.Resolution resolution=null;
        if(issues.stream().noneMatch(i->i.severity()==Severity.ERROR)){
            resolution=TemplateEquipmentResolver.resolve(t,available,choices);
            var selectedCodes=new HashSet<String>();
            for(var step:resolution.steps()){
                if(!step.available()){
                    String details=step.cardio()!=null?step.cardio().missing().toString():
                            step.options().stream().map(o->o.variantCode()+": "+o.status()+" "+o.missing()).toList().toString();
                    var preferred=choices.get(step.order());
                    add(issues,Severity.BLOCKER,preferred==null?"EQUIPMENT_UNAVAILABLE":"PREFERRED_OPTION_UNAVAILABLE",
                            step.order(),preferred,details);
                }else if(step.selected()!=null&&!selectedCodes.add(step.selected().variantCode())){
                    add(issues,Severity.BLOCKER,"DUPLICATE_SELECTED_VARIANT",step.order(),step.selected().optionOrder(),
                            "The same variant would be selected twice; choose an independent alternative before generation.");
                }
            }
        }
        return new Report(t.getCode(),t.getVersion(),List.copyOf(issues),resolution);
    }

    public static List<Issue> validateDefinition(WorkoutDayTemplate t){
        Objects.requireNonNull(t);
        var issues=new ArrayList<Issue>();
        var slots=new TreeMap<Integer,List<WorkoutTemplateExercise>>();
        var cardio=new TreeMap<Integer,WorkoutTemplateCardioBlock>();
        var type=t.getDayType();
        boolean beginner=t.getExperienceLevel()==WorkoutDayTemplate.ExperienceLevel.BEGINNER;
        if(type==null||t.getExperienceLevel()==null||t.getVersion()<1||blank(t.getCode())||blank(t.getName())||blank(t.getSourceReference())){
            error(issues,"INVALID_IDENTITY",null,null,"Template identity, level and source are required.");
            return List.copyOf(issues);
        }
        for(var e:t.getExercises())slots.computeIfAbsent(e.getExerciseOrder(),ignored->new ArrayList<>()).add(e);
        for(var b:t.getCardioBlocks()){
            if(cardio.putIfAbsent(b.getBlockOrder(),b)!=null)
                error(issues,"DUPLICATE_CARDIO_ORDER",b.getBlockOrder(),null,"Duplicate cardio position.");
        }
        var orders=new TreeSet<>(slots.keySet());
        for(var order:cardio.keySet())if(!orders.add(order))
            error(issues,"STEP_COLLISION",order,null,"Exercise and cardio share the same position.");
        int expected=1;
        for(int order:orders)if(order!=expected++)
            error(issues,"STEP_ORDER",order,null,"Step positions must start at one and be contiguous.");
        if(type==WorkoutDayType.REST){
            if(!orders.isEmpty()||!t.getCircuits().isEmpty())error(issues,"REST_CONTENT",null,null,"Rest must be empty.");
        }else if(orders.isEmpty())error(issues,"EMPTY_TEMPLATE",null,null,"An active day must contain planned work.");
        if(type==WorkoutDayType.CARDIO&&!slots.isEmpty())error(issues,"CARDIO_EXERCISES",null,null,"Use continuous cardio blocks.");
        if(type==WorkoutDayType.CARDIO&&cardio.isEmpty())error(issues,"CARDIO_REQUIRED",null,null,"Cardio day requires cardio.");
        if(type==WorkoutDayType.MIXED&&(slots.isEmpty()||cardio.isEmpty()))
            error(issues,"MIXED_CONTENT",null,null,"Mixed beginner library days require exercise and cardio.");
        if(type!=WorkoutDayType.CARDIO&&type!=WorkoutDayType.MIXED&&type!=WorkoutDayType.CONDITIONING&&!cardio.isEmpty())
            error(issues,"CARDIO_CATEGORY",null,null,"Cardio does not belong in this day-template category.");
        if(type==WorkoutDayType.CONDITIONING&&t.getCircuits().isEmpty())
            warning(issues,"CONDITIONING_WITHOUT_CIRCUIT",null,null,"Review conditioning format.");

        var priorVariants=new HashMap<String,Integer>();
        long primarySets=0;
        for(var entry:slots.entrySet()){
            int order=entry.getKey(),optionNo=1;
            var options=entry.getValue();
            var primary=options.getFirst();
            var primaryPattern=pattern(primary);
            var primaryDose=primary.getPrescription();
            var variants=new HashSet<String>();
            if(primaryDose!=null)primarySets+=primaryDose.getSets();
            for(var o:options){
                int option=o.getOptionOrder();
                if(option!=optionNo++)error(issues,"OPTION_ORDER",order,option,"Primary and alternatives must be contiguous.");
                var v=o.getVariant();var p=o.getPrescription();
                if(v==null||v.getExercise()==null||blank(v.getCode())){
                    error(issues,"MISSING_VARIANT",order,option,"Missing catalogue reference.");continue;
                }
                if(!variants.add(v.getCode()))error(issues,"DUPLICATE_OPTION",order,option,"Duplicate variant in slot.");
                var previous=priorVariants.putIfAbsent(v.getCode(),order);
                if(previous!=null&&previous!=order)
                    warning(issues,"VARIANT_REUSED",order,option,"Variant also occurs at position "+previous+".");
                var exercise=v.getExercise();
                if(!v.isActive()||!exercise.isActive()||(beginner&&v.isRequiresCaution()))
                    error(issues,"INELIGIBLE_VARIANT",order,option,"Inactive or caution variant not allowed for this level.");
                if(v.getRequiredFacility()==null||BeginnerTemplateRequirements.forVariant(v.getCode()).isEmpty())
                    error(issues,"UNREVIEWED_REQUIREMENTS",order,option,"Explicit equipment requirements are missing.");
                if(!categoryMatches(type,exercise))
                    error(issues,"EXERCISE_CATEGORY",order,option,"Exercise category or movement pattern conflicts with day type.");
                if(primaryPattern!=null&&!compatible(primaryPattern,pattern(o)))
                    error(issues,"ALTERNATIVE_PATTERN",order,option,"Alternative changes the intended movement pattern.");
                if(primary.getVariant()!=null&&primary.getVariant().getExercise()!=null
                        &&primary.getVariant().getExercise().getExerciseCategory()!=exercise.getExerciseCategory())
                    error(issues,"ALTERNATIVE_CATEGORY",order,option,"Alternative changes exercise category.");
                if(p==null||p.getUnit()==null||p.getCountingMode()==null){
                    error(issues,"MISSING_PRESCRIPTION",order,option,"Unit, counting and prescription are required.");continue;
                }
                if(p.getSets()<1||p.getTargetMin()<1||p.getTargetMax()<p.getTargetMin()||p.getRestSeconds()<0)
                    error(issues,"INVALID_DOSE",order,option,"Invalid series, range or recovery.");
                if(!p.getUnit().name().equals(exercise.getDefaultUnit()))
                    error(issues,"UNIT_MISMATCH",order,option,"Target unit does not match exercise.");
                if(p.getCountingMode()==TrainingPrescription.CountingMode.PER_SIDE&&v.getLaterality()!=Laterality.UNILATERAL
                        &&v.getLaterality()!=Laterality.ALTERNATING&&v.getLaterality()!=Laterality.ISO_LATERAL)
                    error(issues,"COUNTING_MISMATCH",order,option,"Variant does not support paired-side targets.");
                if(primaryDose!=null&&(p.getUnit()!=primaryDose.getUnit()||p.getSets()!=primaryDose.getSets()))
                    error(issues,"ALTERNATIVE_DOSE",order,option,"Alternative must preserve unit and number of prescribed series.");
                var min=p.getTargetRirMin();var max=p.getTargetRirMax();
                if((min==null)!=(max==null)||(min!=null&&max!=null&&(p.getUnit()!=TrainingPrescription.Unit.REPETITIONS||min<0||max>10||min>max)))
                    error(issues,"INVALID_RIR",order,option,"Invalid RIR target.");
                if(exercise.getExerciseCategory()==ExerciseCategory.MOBILITY&&(min!=null||max!=null))
                    error(issues,"MOBILITY_RIR",order,option,"Gentle mobility must not use strength RIR targets.");
                if(beginner&&(p.getSets()>3||p.getTargetMax()>(p.getUnit()==TrainingPrescription.Unit.SECONDS?60:30)
                        ||(min!=null&&min<2)))
                    warning(issues,"BEGINNER_DOSE_REVIEW",order,option,"Dose outside the initial library review envelope; assess suitability.");
                if(p.getRestSeconds()>3600)
                    error(issues,"REST_UNSUPPORTED",order,option,"Individual recovery exceeds session editing support.");
                if(blank(o.getRationale())||blank(o.getRequirementNotes()))
                    error(issues,"MISSING_EXECUTION_CUES",order,option,"Preserve rationale and equipment/safety cues.");
            }
        }
        boolean seenMain=false,seenCoolDown=false;
        long cardioMax=0;
        for(var entry:cardio.entrySet()){
            int order=entry.getKey();var b=entry.getValue();var p=b.getPrescription();
            if(p==null||p.getModality()==null||p.getPhase()==null||p.getIntensity()==null){
                error(issues,"CARDIO_PRESCRIPTION",order,null,"Cardio prescription is incomplete.");continue;
            }
            if(p.getDurationMinSeconds()<1||p.getDurationMaxSeconds()<p.getDurationMinSeconds()
                    ||(p.getTargetDistanceMeters()!=null&&(p.getTargetDistanceMeters().signum()<=0
                    ||p.getTargetDistanceMeters().stripTrailingZeros().scale()>2
                    ||p.getTargetDistanceMeters().compareTo(new java.math.BigDecimal("9999999999.99"))>0)))
                error(issues,"CARDIO_DOSE",order,null,"Invalid cardio duration or distance.");
            cardioMax+=p.getDurationMaxSeconds();
            if(beginner&&p.getIntensity()==CardioPrescription.Intensity.VIGOROUS)
                error(issues,"BEGINNER_CARDIO_INTENSITY",order,null,"Beginner library does not use vigorous cardio.");
            if(p.getPhase()==CardioPrescription.Phase.WARM_UP&&(seenMain||seenCoolDown||!slots.headMap(order).isEmpty()))
                error(issues,"CARDIO_PHASE_ORDER",order,null,"Warm-up must precede main work.");
            if(p.getPhase()==CardioPrescription.Phase.MAIN){
                if(seenCoolDown)error(issues,"CARDIO_PHASE_ORDER",order,null,"Main cardio cannot follow cool-down.");
                seenMain=true;
            }
            if(p.getPhase()==CardioPrescription.Phase.COOL_DOWN){
                if((!seenMain&&slots.headMap(order).isEmpty())||!slots.tailMap(order,false).isEmpty())
                    error(issues,"CARDIO_PHASE_ORDER",order,null,"Cool-down must follow main work.");
                seenCoolDown=true;
            }
            if(p.getPhase()!=CardioPrescription.Phase.MAIN&&p.getIntensity()!=CardioPrescription.Intensity.EASY)
                warning(issues,"CARDIO_TRANSITION_INTENSITY",order,null,"Review warm-up or cool-down intensity.");
            if(blank(b.getInstructions()))error(issues,"MISSING_CARDIO_CUES",order,null,"Cardio execution cues are required.");
        }
        if(!cardio.isEmpty()&&!seenMain&&slots.isEmpty())
            error(issues,"CARDIO_MAIN_REQUIRED",null,null,"No main activity is defined.");
        if(beginner&&cardioMax>3600)warning(issues,"CARDIO_DURATION_REVIEW",null,null,"Review extended beginner cardio duration.");

        var circuitOrders=new HashSet<Integer>();
        for(var c:t.getCircuits()){
            int first=c.getFirstExerciseOrder(),last=c.getLastExerciseOrder(),rounds=c.getRounds();
            if(first<1||last<=first||rounds<1||rounds>30||c.getTransitionRestSeconds()<0||c.getRoundRestSeconds()<0){
                error(issues,"CIRCUIT_RANGE",first,null,"Invalid circuit boundaries, rounds or recovery.");continue;
            }
            // Iterate actual slots, not the untrusted inclusive range.
            var members=slots.subMap(first,true,last,true);
            if(members.size()!=(long)last-first+1||!cardio.subMap(first,true,last,true).isEmpty())
                error(issues,"CIRCUIT_STATIONS",first,null,"Circuit must cover consecutive exercise slots only.");
            for(var member:members.entrySet()){
                if(!circuitOrders.add(member.getKey()))error(issues,"CIRCUIT_OVERLAP",member.getKey(),null,"Circuits cannot overlap.");
                for(var o:member.getValue()){
                    var p=o.getPrescription();
                    if(p==null||p.getSets()!=1||p.getRestSeconds()!=0)
                        error(issues,"CIRCUIT_STATION_DOSE",member.getKey(),o.getOptionOrder(),"One set per round; recovery belongs to circuit.");
                }
            }
            primarySets+=(long)members.size()*(rounds-1);
            if(blank(c.getName())||blank(c.getInstructions()))
                error(issues,"MISSING_CIRCUIT_CUES",first,null,"Circuit name and execution instructions required.");
            if(beginner&&(rounds>3||c.getTransitionRestSeconds()==0||c.getRoundRestSeconds()==0))
                warning(issues,"CIRCUIT_DOSE_REVIEW",first,null,"Review rounds and recovery for beginner conditioning.");
        }
        if(beginner&&primarySets>16)
            warning(issues,"SESSION_VOLUME_REVIEW",null,null,"Review total planned series for beginner session.");
        return List.copyOf(issues);
    }

    private static MovementPattern pattern(WorkoutTemplateExercise o){
        return o.getVariant()==null||o.getVariant().getExercise()==null?null:o.getVariant().getExercise().getMovementPattern();
    }
    private static boolean compatible(MovementPattern a,MovementPattern b){
        return a==b||(a==SQUAT||a==LUNGE)&&(b==SQUAT||b==LUNGE);
    }
    private static boolean categoryMatches(WorkoutDayType type,Exercise e){
        var category=e.getExerciseCategory();var p=e.getMovementPattern();
        if(category==null||p==null)return false;
        if(type==WorkoutDayType.MOBILITY)return category==ExerciseCategory.MOBILITY;
        if(type==WorkoutDayType.CORE)return category==ExerciseCategory.CORE&&CORE.contains(p);
        if(type==WorkoutDayType.REST||type==WorkoutDayType.CARDIO)return false;
        if(category==ExerciseCategory.CORE)return type==WorkoutDayType.FULL_BODY||type==WorkoutDayType.CONDITIONING||type==WorkoutDayType.MIXED;
        if(category!=ExerciseCategory.STRENGTH)return false;
        return switch(type){
            case PUSH -> PUSH.contains(p);
            case PULL -> PULL.contains(p);
            case UPPER -> PUSH.contains(p)||PULL.contains(p);
            case LEGS,LOWER -> LOWER.contains(p);
            case ARMS -> p==ELBOW_FLEXION||p==ELBOW_EXTENSION;
            case FULL_BODY,CONDITIONING,MIXED -> true;
            default -> false;
        };
    }
    private static boolean blank(String s){return s==null||s.isBlank();}
    private static void add(List<Issue> i,Severity s,String c,Integer step,Integer option,String d){i.add(new Issue(s,c,step,option,d));}
    private static void error(List<Issue> i,String c,Integer step,Integer option,String d){add(i,Severity.ERROR,c,step,option,d);}
    private static void warning(List<Issue> i,String c,Integer step,Integer option,String d){add(i,Severity.WARNING,c,step,option,d);}
}
