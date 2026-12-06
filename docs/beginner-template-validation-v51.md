# Phase 6D — Central template validation gate (V51)

TemplateValidationService validates the complete definition loaded by explicit code and version in a read-only transaction, then resolves equipment against a caller-supplied inventory. It returns stable issue codes, severity, step and option positions, details and the actual resolution. No public controller, migration, user-plan writes or automatic adjustments. Generation in 6E must use this gate within the same transaction, require readyForGeneration(), and preserve its selected option prescriptions and execution cues. This report is not a publication approval or a physical suitability assessment.

## Severity
- ERROR: invalid definition; no equipment selection or generation. Every option is validated, including alternatives not selected by the current inventory.
- BLOCKER: valid definition but no available option/cardio capability, or duplicate variant selected at two positions. No partial plan generation. No silent deletion, invented substitution, or global backtracking.
- WARNING: review suggested, not a technical block. Repeated variants across slots, beginner dose outside the initial library review envelope, cardio transition intensity, conditioning without circuit, longer cardio or session volume. Future generation UI should show warnings and require appropriate review; they are not medical clearance.

## Rules
Check identity/source, active-day content, rest emptiness, contiguous mixed step order, unique cardio and option positions, active and eligible variants, explicit equipment policy, category and broad movement pattern compatibility, consistent alternative unit and set count, valid ranges, RIR and laterality, supported individual rest, and nonblank rationale/requirements. Alternatives may differ in target values and counting mode; squat/lunge is an explicitly permitted knee-dominant family. Different exercises with the same pattern are not assumed physiologically equivalent. Category policies are intentionally scoped to the current beginner library, not every possible custom training day.
Cardio: valid duration/distance, no vigorous beginner cardio, warm-up before main work, cool-down after main work, instructions, and main activity for cardio-only templates. No forced modality substitutions.
Circuits: consecutive exercise slots only, no overlap, valid rounds/rest, all options one set per round and zero individual rest, name and instructions. Count rounds once in review volume. 
Beginner review thresholds (not evidence-based safety boundaries): more than 3 sets per slot, >30 reps or >60 seconds per target, RIR minimum below 2, >16 planned sets, >3600 seconds cardio, >3 rounds or zero circuit recovery. Warnings are not personalized prescriptions or medical assessment.
The current resolver is internal and remains independently usable for preview. Only this gate should be used for future generation. It checks cues are present, not that they are clinically appropriate, and does not yet copy them into saved plans or session snapshots; that is 6E. Exact equipment registry is still code-based and availability is self-reported. Professional review and real UI checks still required.

## Tests
PostgreSQL validates all 26 definitions (13 codes x two versions), full inventory and selected restricted inventories. Unit tests cover missing equipment, invalid category, incompatible alternatives, dose warnings, inactive catalogue, missing cues, duplicate selections, cardio phase order, mixed content, rest and corrupted circuit prescription. No existing plan or session behavior changed.
