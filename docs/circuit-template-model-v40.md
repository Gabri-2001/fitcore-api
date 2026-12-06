# FitCore V40 — Circuit scheduling in templates
Phase 3C. Additive persistence and domain support; no saved-plan, session, UI or seed changes.

## Execution contract
- A circuit groups an inclusive contiguous range of previously defined exercise slots; at least two. Cardio can precede/follow a circuit but cannot be a station. Nested/overlapping circuits are rejected; multiple disjoint circuits are supported.
- Each option in a station has sets=1 and restSeconds=0: one set per round; recovery is owned by the circuit. Alternatives replace the principal, never add extra sets. A late alternative must follow the same contract.
- Rounds are 1–30 (structural bound, not a beginner recommendation). Transition and round rest are nonnegative seconds. Zero is no scheduled pause, not a prohibition on resting. No separate rest after final station in each round; between rounds use only round rest; no rest after final round. The model stores planned values, not actual recovery.
- getOrderedSteps is the flat definition view, getExecutionBlocks is the canonical grouped execution view. getPlannedPrimarySets counts ordinary primary sets plus station count × rounds, never alternatives or continuous cardio. Includes mobility sets; not a hypertrophy volume metric. Circuit getPlannedRestSeconds counts only its own scheduled pauses, not total session duration.
- Cross-table membership, overlap and station dose are checked through the aggregate, not all enforced by SQL. Direct seeds or imports must validate the entire aggregate. Stored template versions remain append-only through public mutators; no publication API yet.

## Proposed beginner conditioning
Two comfortable rounds, no speed competition, no jumps or mandatory failure:
1. airSquatBodyweight — 8–10 reps.
2. pushUpKneesBodyweight — 5–8 reps.
3. gluteBridgeBodyweightFloor — 10–12 reps.
4. standingCalfRaiseBodyweight — 10–15 reps.
One set per station per round; 60 seconds between stations, 120 between rounds, longer if needed. Can use one round for adaptation. With two rounds, 8 planned sets and 480 seconds of scheduled recovery (6 transitions × 60 + 1 round break × 120). These targets are proposed, not seeded or professionally reviewed. Confirm catalogue and individual tolerance before publication.

## Next phase
Coordinate saved-plan prescriptions, DTOs, copy/versioning, UI edit/save and session import so ranges, RIR, per-side targets, cardio and circuit semantics are not flattened. Actual set logs and endurance activities must remain separate from planned targets. Do not expose templates before those paths support them. Advanced supersets, nested blocks and timed interval circuits are out of scope.
