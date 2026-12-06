# Phase 6A — Beginner template catalogue readiness (V49)

## Scope and sources
Reaudit the original 13 day-template proposals in beginner-workout-day-templates.md and the later decisions in mobility-catalog-v38.md, cardio-template-blocks-v39.md, circuit-template-model-v40.md and paired-side-counting-v42.md. The catalogue audit fixture is test-only: 50 primary exercise slots, 24 alternative placements, 74 references to 40 distinct variants. REST and CARDIO have no ExerciseVariant slots. MIXED has exercise steps 2–4 because the V39 draft supplies cardio steps 1, 5 and 6. No template is seeded or made public; V49 remains unchanged.

## Implementation decisions for 6B
- PUSH, PULL, LEGS, UPPER, LOWER, FULL_BODY, ARMS and CORE: retain primary order, ranges, sets and recovery from original audit. UPPER inherits explicitly referenced PUSH/PULL replacements. Alternatives are independent options, not added exercises. FULL_BODY optional calves and plank are not included in its default six slots. No automatic duplication of triceps options in ARMS.
- LOWER: lungeBodyweightReverse is PER_SIDE, 6–8 per side; the bilateral airSquatBodyweight replacement must have its own TOTAL target, proposed 8–12 reps, not a copied per-side count. Romanian deadlift is not a beginner option (requires_caution).
- CORE: dead bug is PER_SIDE; front plank SECONDS/TOTAL; knee-supported side plank SECONDS/PER_SIDE. No RIR for timed work.
- CONDITIONING: V40 two rounds, four consecutive stations, one set and zero individual rest per station, 60s transition and 120s between rounds. Eight planned sets, 480s scheduled recovery. No flattening or repeated variants. Preserve the documented 8–10 / 5–8 / 10–12 / 10–15 rep ranges.
- CARDIO: V39 WALK EASY 300s, WALK MODERATE 600–1200s, WALK EASY 300s; 20–30 min, no required distance.
- MIXED: adopt the later V39 proposal (rather than the initial walking-only proposal): WALK EASY 300s, three strength slots (2 x 8–12 each, 150/150/120s rest), STATIONARY_BIKE MODERATE 600–900s, STATIONARY_BIKE EASY 300s. 20–25 min planned cardio. Requires a stationary bike. Walking as a replacement is a future option, not an extra block.
- MOBILITY: adopt the later V38 four gentle mobility families, replacing the wall slide with shoulder circles so the template remains pure MOBILITY. Proposed initial dose one set per exercise (two only as an adaptation), 30–60s recovery. Shoulder circles 6–10 each direction represented as TOTAL 12–20 with explicit equal-direction instructions, not PER_SIDE; other three variants use PER_SIDE with V38 ranges. No required RIR or strength activation.
- REST: empty day, no mandatory activity; optional easy walk outside the prescription.
- Beginner strength RIR 3–4 is an approximate cue where appropriate, not a measured value or a requirement to estimate it precisely. Do not prescribe absolute weights or failure. Mobility and timed work should not be given a fabricated effort target.

## Equipment and support review
Use actual variant codes and catalogue metadata, not localized names. A replacement must have independently compatible unit, counting mode and requirements.
- Dumbbell flat/incline presses and seated overhead press need an appropriate bench/seat; incline rear-delt fly needs a suitable inclined bench. V29 required_facility does not encode every external-load support. Keep explicit requirement notes even when the catalogue says NONE.
- Cable movements require appropriate attachments: neutral pulldown and seated row neutral handle, pronated pulldown bar, triceps rope or straight bar as specified by variant; avoid forcing very wide grip. Machines may require plates or weight stacks according to equipment. Check the actual facility before recommending.
- Floor movements need suitable floor space and comfortable support; optional stable hand support for calf raises or balance. Ankle mobility requires a wall; shoulder circles do not. Wall slide is an optional scapular-control movement, not an automatic pure mobility replacement.
- Walking requires a safe suitable surface; mixed requires a stationary bike. Cardio alternatives and availability resolution are future work (6C).

## Automated checks
FlywayPostgresIntegrationTest.auditsEveryBeginnerTemplateCatalogReferenceAgainstMigratedDatabase resolves every fixture code against migrated PostgreSQL, requires active variants and exercises, matching units and compatible per-side laterality, no caution variants and correct mobility classification. Checks primary slot counts for all 13 types and contiguous alternative orders. Separately checks wall requirements and Romanian deadlift caution flag. Test does not write any template or result. Equipment availability is not inferred from catalogue metadata alone.

## Remaining gates
6B: seed/build versioned definitions with exact prescriptions and source references; 6C: structured alternative requirements/availability; 6D: validate complete aggregate and dose/circuit/cardio constraints; 6E: independent saved-plan generation and regression tests. No publication or personalized weekly plan in this phase. Exercise professional review of dosage, suitability and progression remains required before public release; this audit is a technical check, not clinical or sports certification.
