# Phase 6B — Beginner day template seed (V50)

V50 seeds thirteen internal version-1 definitions with stable codes fitcore-beginner-{day-type in lowercase kebab case}. Each is BEGINNER, with Spanish display name, description, source reference and ordered prescribed options. Existing plans, sessions, variants, executed records and public routes remain unchanged. No selector/import is enabled. Version 1 is intended to remain immutable; future revisions use a new version, not edits to this migration.

| Type | Primary slots | Planned sets (including mobility) | Alternatives | Cardio |
|---|---:|---:|---:|---|
| PUSH | 5 | 10 | 5 | — |
| PULL | 4 | 8 | 4 | — |
| LEGS | 5 | 10 | 4 | — |
| UPPER | 6 | 12 | 6 | — |
| LOWER | 5 | 10 | 5 | — |
| FULL_BODY | 6 | 12 | 0 | — |
| ARMS | 4 | 8 | 0 | — |
| CORE | 4 | 8 | 0 | — |
| CONDITIONING | 4 | 8 (2 rounds) | 0 | — |
| REST | 0 | 0 | 0 | — |
| CARDIO | 0 | 0 | 0 | 20–30 min WALK |
| MOBILITY | 4 | 4 | 0 | — |
| MIXED | 3 | 6 | 0 | 20–25 min WALK + STATIONARY_BIKE |

Exactly 50 primary slots, 24 alternative placements, 74 option rows, 40 distinct variant codes, six cardio blocks and one circuit. V50 resolves active catalogue entries and checks unit, caution, laterality and mobility eligibility before writing options; failure to resolve any expected option aborts the transaction. Combined step orders checked in migration. PostgreSQL integration test compares the actual persisted option inventory to the independently audited V49 fixture, checks counts, rest day, prescriptions, ordered blocks and circuit recovery.

## Dose decisions
As agreed in the 6A audit, standard strength uses two working sets, RIR 3–4 as an approximate cue for repetition targets. Timed work, gentle mobility and comfortable conditioning omit RIR. Mobility uses one set and 30 s scheduled rest, with 6–10 shoulder circles in each direction (12–20 total). Conditioning uses two rounds, 60s between stations and 120s between rounds. The lower bilateral squat alternative uses 8–12 total rather than the lunge's 6–8 per side. No forced weights, speed, distance, calories or measured results.

Alternative equipment/support requirements are descriptive notes, not availability checks. Alternatives reuse the audited slot dose except where explicitly changed, and are not assumed physiologically equivalent. No automatic alternative selection yet; 6C will address structured availability and more options. The rationale field carries special execution instructions such as shoulder direction counts; future plan import must preserve meaningful cues rather than silently drop them. 6D validates the complete aggregate and 6E builds independent editable plans. Exercise professional review of dosage and suitability remains pending before public release.
