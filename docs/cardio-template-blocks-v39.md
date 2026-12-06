# FitCore V39 — Planned cardio and mixed day foundations

Phase 3B. Additive migration and domain model only; no new endpoints, seeds, editor changes or executed activity records.

## Contract
A cardio block is continuous planned activity, not an ExerciseVariant, lifting set, lap or logged endurance activity. The modality distinguishes walking, running, trail running, walking/running on a treadmill, cycling and stationary bike. Each maps explicitly to the existing V32 activity type. Duration range is inclusive in seconds; fixed duration has min=max. Distance in metres is optional, positive when supplied, with two decimal places. No forced future distance, calories, speed, power, heart rate or measured RIR. Phase is warm-up, main or cool-down. Intensity is EASY, MODERATE or VIGOROUS; beginner template policy allows easy/moderate only. Instructions can carry a talk-test cue, not a medical assessment.

All exercise slots and cardio blocks share one contiguous order. An exercise slot can have alternatives (choose one), a cardio block is one step. The aggregate rejects collisions, gaps, nonempty rest templates and edits to persisted definitions. SQL enforces uniqueness within each table, not cross-table uniqueness; direct SQL seeds must validate combined order and category completeness before publication. No circuit/repeat semantics yet. No cardio alternatives or structured equipment availability checks yet. No attempt to convert planned data into actual logs. Existing workout plans, sessions, and endurance_activities are untouched.

## Draft beginner cardio
1. WALK, WARM_UP, EASY, 300–300 seconds.
2. WALK, MAIN, MODERATE, 600–1200 seconds (comfortable conversational pace; reduce if needed).
3. WALK, COOL_DOWN, EASY, 300–300 seconds.
Total 20–30 min. Optional stationary-bike equivalent can be a separate template later.

## Draft mixed day
1. WALK, WARM_UP, EASY, 300 seconds.
2. legPressMachineSelectorizedSeated, 2 x 8–12, 150 s rest.
3. chestPressMachinePronatedMediumGrip, 2 x 8–12, 150 s rest.
4. seatedCableRowNeutralGrip, 2 x 8–12, 120 s rest.
5. STATIONARY_BIKE, MAIN, MODERATE, 600–900 seconds.
6. STATIONARY_BIKE, COOL_DOWN, EASY, 300 seconds.
These are proposals, not seeded or reviewed prescriptions. No target distance for either. Before publishing, verify catalogue, equipment, safety, weekly balance and beginner suitability.

## Follow-up
V38 regression fixture corrected to use overheadPressDumbbellSeated (present in fixture); coverage assertion retained. V39 adds unit and PostgreSQL persistence tests, including reload and absence of executed activity writes. Next add circuit scheduling, then coordinated saved-plan prescriptions and UI/import support. A mixed day must not silently drop cardio on save or session load. Do not expose templates before those paths support them.
