# FitCore — Template model V37

Phase 2, data foundation only. V37 is additive and does not change workout_plans, workout_days, workout_exercises or executed sets. No template is seeded, exposed or importable yet.

## Contract
- WorkoutDayTemplate: stable code + positive version, existing WorkoutDayType, experience level, description, source reference. Persisted versions are intended to be append-only (the aggregate prevents addOption after ID assignment; publication/administration and database-level immutability are not implemented).
- WorkoutTemplateExercise: a reference to a real ExerciseVariant, contiguous exercise slots, option 1 primary and options 2+ replacements. Each alternative has its own prescription and requirements/rationale.
- TrainingPrescription: positive sets, inclusive targetMin/targetMax, REPETITIONS or SECONDS, TOTAL or PER_SIDE, optional paired RIR range 0–10 only for repetition targets, and nonnegative restSeconds. Fixed targets are min=max. RIR is planned, not a measured value.
- PER_SIDE means the target applies to each side, not that the number of sets is doubled. Allowed only for compatible catalogue laterality; audit any incorrect metadata before importing.
- REST has zero options. Empty non-rest definitions may exist during drafting; future publishing must reject incomplete drafts. Beginner options require active variants/exercises and no requires_caution flag. This is not a full sports safety check.

## Future integration gates
The existing editor serializes single reps/seconds and the plan/session conversion uses the legacy model. Adding range fields to those tables without coordinated UI changes risks silent data loss. V37 deliberately leaves those contracts untouched. Next implement catalog gaps (mobility, planned endurance activities and mixed days) and then evolve saved plan prescriptions, DTOs, frontend load/edit/save/duplicate and session import together. Preserve single-target legacy payloads and version snapshots. Do not copy planned targets into actual RIR, weight, or reps. Do not silently flatten ranges or expand alternatives. For alternative equipment, structured extra requirements and availability validation remain future work; requirementNotes is descriptive only.

Before seeding reviewed templates: validate against migrated PostgreSQL and review exercise dosage, laterality, requirements, progression and weekly coverage. Cardio, mobility and mixed are not represented as fully usable templates until supported. Conditioning circuit scheduling also remains future work; sequential prescriptions can be represented today. This is not the final personalized planning engine.
