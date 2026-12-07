package com.gabri.fitcoreapi.workout.domain;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import static com.gabri.fitcoreapi.workout.domain.TemplateCapability.*;

/** Curated, fail-closed requirements for the beginner library; no parsing of prose or guessing by muscle. */
public final class BeginnerTemplateRequirements {
    private BeginnerTemplateRequirements() {}
    private static final Map<String,Set<TemplateCapability>> EXERCISES=Map.ofEntries(
        Map.entry("chestPressMachinePronatedMediumGrip",Set.of(CHEST_PRESS_MACHINE)),
        Map.entry("benchPressDumbbellFlatNeutralGrip",Set.of(DUMBBELLS,FLAT_BENCH)),
        Map.entry("benchPressDumbbellInclineNeutralGrip",Set.of(DUMBBELLS,INCLINE_BENCH)),
        Map.entry("chestPressMachineInclinePronatedMediumGrip",Set.of(INCLINE_CHEST_PRESS_MACHINE,COMPATIBLE_WEIGHT_PLATES)),
        Map.entry("overheadPressMachineSeated",Set.of(SHOULDER_PRESS_MACHINE)),
        Map.entry("overheadPressDumbbellSeated",Set.of(DUMBBELLS,STABLE_SEAT)),
        Map.entry("lateralRaiseMachineSeated",Set.of(LATERAL_RAISE_MACHINE)),
        Map.entry("lateralRaiseDumbbellStanding",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("tricepsPushdownCableRope",Set.of(HIGH_CABLE,ROPE_ATTACHMENT,STANDING_SPACE)),
        Map.entry("tricepsPushdownCableStraightBar",Set.of(HIGH_CABLE,STRAIGHT_BAR_ATTACHMENT,STANDING_SPACE)),
        Map.entry("latPulldownNeutralMediumGripToChest",Set.of(LAT_PULLDOWN_STATION,NEUTRAL_PULLDOWN_HANDLE)),
        Map.entry("latPulldownPronatedWideGripToChest",Set.of(LAT_PULLDOWN_STATION,PULLDOWN_BAR)),
        Map.entry("seatedCableRowNeutralGrip",Set.of(SEATED_CABLE_ROW_STATION,NEUTRAL_ROW_HANDLE)),
        Map.entry("machineRowSelectorisedNeutralMediumGrip",Set.of(NEUTRAL_ROW_MACHINE)),
        Map.entry("rearDeltFlyMachineSeated",Set.of(REAR_DELT_MACHINE)),
        Map.entry("rearDeltFlyDumbbellChestSupportedIncline",Set.of(DUMBBELLS,INCLINE_BENCH)),
        Map.entry("bicepsCurlDumbbellStandingSupinated",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("bicepsCurlEzBarStanding",Set.of(EZ_BAR,COMPATIBLE_WEIGHT_PLATES,STANDING_SPACE)),
        Map.entry("legPressMachineSelectorizedSeated",Set.of(SELECTORIZED_LEG_PRESS)),
        Map.entry("legPressMachineMidFeet",Set.of(PLATE_LOADED_LEG_PRESS,COMPATIBLE_WEIGHT_PLATES)),
        Map.entry("legCurlMachineSeated",Set.of(SEATED_LEG_CURL_MACHINE)),
        Map.entry("legCurlMachineProne",Set.of(PRONE_LEG_CURL_MACHINE)),
        Map.entry("legExtensionMachineSeated",Set.of(LEG_EXTENSION_MACHINE)),
        Map.entry("gluteBridgeBodyweightFloor",Set.of(FLOOR_SPACE)),
        Map.entry("hipThrustMachinePlateLoaded",Set.of(HIP_THRUST_MACHINE,COMPATIBLE_WEIGHT_PLATES)),
        Map.entry("standingCalfRaiseMachineStanding",Set.of(CALF_RAISE_MACHINE,COMPATIBLE_WEIGHT_PLATES)),
        Map.entry("standingCalfRaiseBodyweight",Set.of(STANDING_SPACE)),
        Map.entry("lungeBodyweightReverse",Set.of(STANDING_SPACE)),
        Map.entry("airSquatBodyweight",Set.of(STANDING_SPACE)),
        Map.entry("hammerCurlDumbbellStanding",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("overheadTricepsExtensionCableRope",Set.of(LOW_CABLE,ROPE_ATTACHMENT,STANDING_SPACE)),
        Map.entry("crunchBodyweight",Set.of(FLOOR_SPACE)),
        Map.entry("deadBugBodyweightAlternating",Set.of(FLOOR_SPACE)),
        Map.entry("plankBodyweightFront",Set.of(FLOOR_SPACE)),
        Map.entry("sidePlankBodyweightKneeBent",Set.of(FLOOR_SPACE)),
        Map.entry("pushUpKneesBodyweight",Set.of(FLOOR_SPACE)),
        Map.entry("shoulderArmCirclesBodyweightStanding",Set.of(STANDING_SPACE)),
        Map.entry("thoracicRotationBodyweightSideLying",Set.of(FLOOR_SPACE)),
        Map.entry("hipRotation9090BodyweightSeated",Set.of(FLOOR_SPACE)),
        Map.entry("ankleDorsiflexionMobilityBodyweightWall",Set.of(WALL,STANDING_SPACE)),
        Map.entry("overheadPressDumbbellStanding",Set.of(DUMBBELLS,STANDING_SPACE)),
        Map.entry("oneArmDumbbellRowChestSupportedIncline",Set.of(DUMBBELLS,INCLINE_BENCH)),
        Map.entry("legCurlBandStandingSingleLeg",Set.of(RESISTANCE_BAND,SECURE_LOW_BAND_ANCHOR,STABLE_HAND_SUPPORT,STANDING_SPACE)),
        Map.entry("hammerCurlCableRopeStanding",Set.of(LOW_CABLE,ROPE_ATTACHMENT,STANDING_SPACE)),
        Map.entry("overheadTricepsExtensionDumbbellSeated",Set.of(DUMBBELLS,STABLE_SEAT))
    );

    /** Exact scope of the curated library; not a claim about the full catalogue. */
    public static Set<String> reviewedVariantCodes() { return EXERCISES.keySet(); }

    public static Optional<Set<TemplateCapability>> forVariant(String code) {
        return Optional.ofNullable(EXERCISES.get(code));
    }
    public static Set<TemplateCapability> forCardio(CardioPrescription.Modality modality) {
        return switch(modality) {
            case WALK -> Set.of(SAFE_WALKING_SURFACE);
            case RUN -> Set.of(SAFE_RUNNING_SURFACE);
            case TRAIL_RUN -> Set.of(SAFE_TRAIL);
            case TREADMILL_WALK,TREADMILL_RUN -> Set.of(TREADMILL);
            case BIKE -> Set.of(OUTDOOR_BIKE);
            case STATIONARY_BIKE -> Set.of(STATIONARY_BIKE);
        };
    }
}
