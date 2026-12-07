package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.workout.domain.BeginnerTemplateRequirements;
import com.gabri.fitcoreapi.workout.domain.TemplateCapability;
import java.util.*;
import static com.gabri.fitcoreapi.workout.domain.TemplateCapability.*;

/** Additional exact-code equipment audit. Not a change to the daily-template requirements. */
public final class PersonalCandidateRequirements {
    private PersonalCandidateRequirements(){}
    public static final String VERSION="personal-candidate-requirements-v2";
    private static final Map<String,Set<TemplateCapability>> ADDITIONAL=Map.ofEntries(
        // V4/V20: bench press requires matching bench and safe bar supports.
        Map.entry("benchPressBarbellFlatMediumGrip",Set.of(BARBELL,BARBELL_COLLARS,COMPATIBLE_WEIGHT_PLATES,FLAT_BENCH,BARBELL_BENCH_SUPPORTS_WITH_SAFETIES)),
        Map.entry("benchPressBarbellInclineMediumGrip",Set.of(BARBELL,BARBELL_COLLARS,COMPATIBLE_WEIGHT_PLATES,INCLINE_BENCH,BARBELL_BENCH_SUPPORTS_WITH_SAFETIES)),
        Map.entry("benchPressDumbbellFlatPronatedGrip",Set.of(DUMBBELLS,FLAT_BENCH)),
        Map.entry("benchPressDumbbellInclinePronatedGrip",Set.of(DUMBBELLS,INCLINE_BENCH)),
        Map.entry("chestFlyDumbbellFlat",Set.of(DUMBBELLS,FLAT_BENCH)),
        Map.entry("chestFlyDumbbellIncline",Set.of(DUMBBELLS,INCLINE_BENCH)),
        // V13/V15/V29: straight pull-up bar, no assumptions about neutral attachments.
        Map.entry("pullUpBodyweightPronatedMediumGrip",Set.of(PULL_UP_BAR)),
        Map.entry("pullUpBodyweightSupinatedMediumGrip",Set.of(PULL_UP_BAR)),
        Map.entry("oneArmDumbbellRowBenchSupported",Set.of(DUMBBELLS,FLAT_BENCH,STANDING_SPACE)),
        Map.entry("shrugDumbbellStanding",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("lateralRaiseDumbbellSeated",Set.of(DUMBBELLS,STABLE_SEAT)),
        Map.entry("bicepsCurlBarbellStanding",Set.of(BARBELL,BARBELL_COLLARS,COMPATIBLE_WEIGHT_PLATES,SAFE_BARBELL_LIFTING_AREA,STANDING_SPACE)),
        Map.entry("bicepsCurlDumbbellInclineSeated",Set.of(DUMBBELLS,INCLINE_BENCH)),
        Map.entry("hammerCurlDumbbellSeated",Set.of(DUMBBELLS,STABLE_SEAT)),
        // V24/V25: controlled free-weight and bodyweight variants.
        Map.entry("frontSquatDumbbellStanding",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("splitSquatDumbbellStandard",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("hipThrustDumbbellBenchSupported",Set.of(DUMBBELLS,SECURED_HIP_THRUST_BENCH,FLOOR_SPACE)),
        Map.entry("gluteKickbackBodyweightQuadruped",Set.of(FLOOR_SPACE)),
        Map.entry("romanianDeadliftDumbbellStanding",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("romanianDeadliftBarbell",Set.of(BARBELL,BARBELL_COLLARS,COMPATIBLE_WEIGHT_PLATES,SAFE_BARBELL_LIFTING_AREA,STANDING_SPACE)),
        Map.entry("backSquatBarbellMediumStance",Set.of(BARBELL,BARBELL_COLLARS,COMPATIBLE_WEIGHT_PLATES,SQUAT_RACK_WITH_SAFETIES,STANDING_SPACE)),
        Map.entry("standingCalfRaiseBodyweightSingleLeg",Set.of(STANDING_SPACE,STABLE_HAND_SUPPORT)),
        Map.entry("seatedCalfRaiseDumbbellSeated",Set.of(DUMBBELLS,STABLE_SEAT)),
        Map.entry("wallSitBodyweight",Set.of(WALL,STANDING_SPACE)),
        Map.entry("hollowHoldBodyweight",Set.of(FLOOR_SPACE)),
        Map.entry("reverseCrunchBodyweightFloor",Set.of(FLOOR_SPACE)),
        Map.entry("sidePlankBodyweightForearm",Set.of(FLOOR_SPACE)),
        Map.entry("legRaiseCaptainChairKneesPelvicTilt",Set.of(CAPTAINS_CHAIR)),
        Map.entry("barbellRowPronatedWideGripToUpperChest",Set.of(BARBELL,BARBELL_COLLARS,COMPATIBLE_WEIGHT_PLATES,SAFE_BARBELL_LIFTING_AREA,STANDING_SPACE))
    );
    // Conservative entry gate for the initial automatic pool. Not a skill certification.
    private static final Set<String> INTERMEDIATE_OR_ABOVE=Set.of(
        "benchPressBarbellFlatMediumGrip","benchPressBarbellInclineMediumGrip",
        "pullUpBodyweightPronatedMediumGrip","pullUpBodyweightSupinatedMediumGrip",
        "romanianDeadliftDumbbellStanding","romanianDeadliftBarbell","backSquatBarbellMediumStance",
        "hollowHoldBodyweight","sidePlankBodyweightForearm","legRaiseCaptainChairKneesPelvicTilt",
        "barbellRowPronatedWideGripToUpperChest");
    public static boolean additional(String code){return ADDITIONAL.containsKey(code);}
    public static boolean requiresIntermediate(String code){return INTERMEDIATE_OR_ABOVE.contains(code);}
    public static Set<String> additionalCodes(){return ADDITIONAL.keySet();}
    public static Set<String> reviewedCodes(){
        var codes=new TreeSet<>(BeginnerTemplateRequirements.reviewedVariantCodes());
        codes.addAll(ADDITIONAL.keySet());return Collections.unmodifiableSet(codes);
    }
    public static Optional<Set<TemplateCapability>> forVariant(String code){
        return BeginnerTemplateRequirements.forVariant(code).or(()->Optional.ofNullable(ADDITIONAL.get(code)));
    }
}
