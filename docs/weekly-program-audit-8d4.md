# Phase 8D.4 — Candidate audit and coverage alternatives (V55)

Scope: six V54 weekly definitions, plus four independent version-2 candidates. No change to public daily selector, personal plans, execution data or user recommendations. All remain INTERNAL / UNDER_REVIEW. The audit test uses the real weekly validator with live migrated catalogue mappings, not manual muscle assignments. It prints WEEK_AUDIT, WEEK_GROUPS, WEEK_MUSCLES and WEEK_FREQUENCY lines (primary/secondary/weighted, group/muscle codes, relative day gaps, duration, warning counts, and home inventory excluded days). Run via Maven verify against PostgreSQL Testcontainers. Full capabilities is a hypothetical equipment scenario, not user inventory; home scenario confirms floor, standing space, walking surface and wall only. Audit observations are versioned catalogue estimates, not measured physiology.

## Changes supported by the prescription review

| Program | V1 resistance sets | V2 candidate | Decision |
|---|---:|---:|---|
| Full body 2 | 24 | 30 | Add one set each of calf raise, lateral raise, crunch per session |
| Full body 3 | 36 | 45 | Same additions; review tolerance before recommending three days |
| Upper/lower 4 | 44 | 48 | Add one lateral and one rear-delt set on upper days |
| Strength/endurance | 24 | 30 | Use expanded full-body day; walking remains unchanged |
| Conditioning | 0 conventional, 16 circuit | unchanged | No reviewed accessible pull station in this inventory; retain limited scope |
| Cardio/mobility | 0 conventional, 8 mobility | unchanged | Introductory aerobic/mobility track, not a complete strength program |

The full-body candidate retains all six base exercise slots and alternatives, with three new accessory slots (15 conventional sets per day). The upper candidate retains all six base slots and alternatives, with two new accessory slots (14 sets). Both reuse V51 reviewed equipment definitions, cues, target ranges and RIR, only reducing the added slot to one set. Lower days are unchanged; direct trunk coverage remains a review item for upper/lower. No new exercise variants or anatomy mappings. No invented home substitutes. Lateral raise needs either a suitable machine or dumbbells; expanded programs may require additional equipment and time. Calf raise can use standing bodyweight, crunch needs floor space. No A/B rotation: the intended improvements are specific and can be evaluated without introducing extra learning variation. No universal volume target or automatic promotion. The audit verifies added primary exposures for shoulders/calves/core (full body), shoulders (upper), retention of existing muscle exposure, unchanged weekly schedule/goals/cardio, and explicit duration trade-off. Group totals are not the sum of muscle rows.

V55 inserts two new distinct daily codes outside the 13-day selector allowlist (version 1) and four weekly version-2 definitions referencing these exact daily IDs plus unchanged V51 v2 days. All six weekly version-1 definitions remain intact. Programs are not medically or professionally approved by passing CI. The audit does not guarantee every muscle's coverage or suitability. Publication requires independent review. Phase 8E should expose only explicitly authorized candidate versions and never select the newest version implicitly; any development preview must display pending review status.
