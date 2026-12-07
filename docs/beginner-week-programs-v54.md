# Phase 8C — Internal beginner weekly program candidates (V54)

V54 inserts six version-1 weekly definitions with 42 relative day positions and 15 goal associations. All 42 slots refer to existing daily version 2 (V51); there are no new daily versions, exercise variants, prescriptions or schema changes. The six programs are INTERNAL / UNDER_REVIEW and do not appear in the existing day selector. No changes to personal plans, session logs or automatic recommendations.

## Candidate matrix
FB = FULL_BODY, U = UPPER, L = LOWER, C = CARDIO, AC = CONDITIONING, M = MOBILITY, R = REST. Day 1 is relative, not a calendar weekday.

| Code suffix | Seven slots | Active days | Conventional resistance sets | Circuit station sets | Mobility sets | Cardio total min | Moderate cardio min |
|---|---|---:|---:|---:|---:|---|---|
| full-body-2 | FB R R FB R R R | 2 | 24 | 0 | 0 | 0 | 0 |
| full-body-3 | FB R FB R FB R R | 3 | 36 | 0 | 0 | 0 | 0 |
| upper-lower-4 | U L R U L R R | 4 | 44 | 0 | 0 | 0 | 0 |
| strength-endurance | FB C R FB C R R | 4 | 24 | 0 | 0 | 40–60 | 20–40 |
| conditioning | AC R C R AC R R | 3 | 0 | 16 | 0 | 20–30 | 10–20 |
| cardio-mobility | C M C R C M R | 5 | 0 | 0 | 8 | 60–90 | 30–60 |

These are arithmetic totals for the seeded definitions, not individual recommendations or muscle-level stimulus measurements. Cardio total includes warm-up and cool-down; only the main walking phase is moderate. Circuit station sets can provide resistance stimulus; separating them does not imply zero strength work. No loads, calories, realized repetitions or completed sessions are inferred.

## Prescriptions, coverage and recovery review
V50/V51 primary FB contains leg press, chest press, lat pulldown, leg curl, row and glute bridge (2 sets each, target RIR 3–4). Two occurrences give four planned sets per exercise; three give six. No dedicated calf, lateral-deltoid or core exercise or vertical press. UPPER contains chest press, pulldown, row, shoulder press, biceps curl and triceps pushdown; LOWER contains leg press, hip thrust, leg curl, reverse lunge and calf raise (2 sets each). No dedicated lateral/rear-delt or trunk exercise in the pair. Do not equate absence of dedicated exercises to absence of muscular participation. Review the selected variant activations and evidence in 8D; no full muscle coverage claim. All programs with full-body strength use nonconsecutive strength days, including the cycle boundary; upper/lower has consecutive different session types, not zero overlap. All references are beginner definitions; higher frequency requires demonstrated tolerance, not just free days. Do not auto-assign.

CONDITIONING uses two rounds of squat, knee push-up, glute bridge and calf raise: four stations x two rounds = eight station sets per occurrence. Two occurrences = 16. No pulling station; not comprehensive resistance training. CARDIO is 5 min easy warm-up + 10–20 min moderate walk + 5 min easy cooldown. MOBILITY includes arm circles, thoracic rotation, hip rotation and ankle dorsiflexion, one set each. No automatic modality substitutions. MIXED not seeded in this initial weekly portfolio because it has a narrower resistance prescription and a mandatory stationary bike; reassess later.

Repeat the existing definitions to avoid unnecessary A/B duplication and preserve learning/trackability. Distinct A/B definitions may be added after a quantitative coverage audit and sports review; do not silently override doses in the weekly model.

## Equipment review
Reuse TemplateValidationService and TemplateEquipmentResolver for every exact occurrence. With all capabilities confirmed, all existing days should be technically generatable. With only floor and standing space, FB remains blocked at vertical pull, leg curl and row; no automatic deletion or invented alternatives. With floor, standing and safe walking surface, conditioning is compatible; cardio-mobility is blocked until a wall is confirmed. Strength-endurance requires a safe walking surface in addition to the complete strength requirements. No stored inventory or weekly resolution endpoint in this phase.

## Acceptance and follow-up
Integration tests assert six definitions, exact seven-slot schedules, active counts, goals, pinned daily versions, daily validation with full equipment, incomplete inventory scenarios, separate circuit/mobility/cardio totals and preservation of both existing daily versions. Tests exercise migrated PostgreSQL and use the existing daily validator. V53 aggregate checks are executed during V54. These are technical acceptance checks, not professional exercise approval. 8D implements server-side weekly analysis, selected-option muscle/group deduplication, incomplete mapping handling, recovery overlap, duration and weekly validation. 8E handles public selector, schedule/provenance and independent plan generation. No browser validation or sports expert review claimed.
