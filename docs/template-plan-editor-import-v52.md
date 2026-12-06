# Phase 7D — Confirmed template import into the plan editor (V52)

The selector's compatible preview now offers Add day to plan. It creates a new in-memory, editable day using the selected exercise prescriptions, cardio positions, grouped circuit boundaries, counting modes, ranges, RIR, recovery and cues. A blocked or stale preview cannot add a day. There is no plan write from the selector itself. The pristine automatic placeholder for a user without a plan may be replaced; all other existing days are preserved. Imported days may be renamed, reordered, duplicated and edited in the normal editor.

## Save contract
The ordinary plan creation/revision endpoints now accept optional day.templateImport:
```json
{
  "code": "fitcore-beginner-conditioning",
  "version": 2,
  "inventory": ["FLOOR_SPACE","STANDING_SPACE"],
  "preferences": [
    {"stepOrder":1,"optionOrder":1},
    {"stepOrder":2,"optionOrder":1},
    {"stepOrder":3,"optionOrder":1},
    {"stepOrder":4,"optionOrder":1}
  ],
  "customized": false
}
```
The editor freezes every selected exercise option, including automatically selected ones, rather than rerunning automatic selection at save. No preference for cardio steps. It submits complete exercise/cardio/circuit prescriptions and preservesTemplateMetadata=true. A new import cannot also claim an existing sourceDayId. The backend checks the exposed library code/version, inventory, all option positions and re-materializes the validated selection inside the write transaction. Missing or unavailable selections abort the save. For an unchanged draft, the canonical server-generated day must equal the submitted day and is what is persisted. Client-supplied names, prescriptions or provenance are not trusted as the canonical source.

The editor compares the full editable day content to its initial serialized snapshot. If modified, customized=true and the save confirmation explicitly warns that manual changes are not evaluated by the equipment selector. The source selection is still revalidated; the submitted edits are handled by existing ordinary plan structural constraints. Historical provenance means "derived from", not current equipment compatibility or an exact copy. Subsequent revisions use existing owned sourceDayId provenance logic. Neither inventory nor initial selected options are stored separately in the database; the actual saved prescriptions, cues and source code/version are persisted. No new migration.

## Activation and concurrency
Adding a day never activates a plan. The user must explicitly save and confirm imported days. POST with an import is rejected if an active plan appeared since the editor loaded; PUT revises only the explicitly addressed active version. All WorkoutPlanService write operations (create, revise, duplicate, reorder) now take the same per-user pessimistic lock as the internal initial-template generator before looking up the current plan. This serializes in-application plan writes, not arbitrary external DB writes. Historical legacy POST without an import retains its prior explicit-replacement semantics. An old inactive revision is rejected; client should reload and reapply its draft if it is stale. No automatic conflict merge.

Tests include all 13 templates saved through the existing plan service on migrated PostgreSQL, exact source confirmation, edited copy and preserved previous version, missing preferences/inventory and stale initial creation; frontend tests cover draft conversion, mixed activity ordering, circuit rounds, time/side and cue preservation and source-level save guards. Existing auth/ownership and preview tests remain. No real-browser visual/accessibility testing, load/concurrency stress testing or sports suitability assessment yet. Professional review is still required before public launch. Inventory is temporary, not a stored user profile.
