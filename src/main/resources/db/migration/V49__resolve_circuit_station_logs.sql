-- V49: explicit omission is not a performed set. Resolution time supports recovering rest timers.
ALTER TABLE exercise_set_logs ADD COLUMN circuit_skipped boolean NOT NULL DEFAULT false,
    ADD COLUMN circuit_resolved_at timestamp(6) with time zone;
ALTER TABLE exercise_set_logs ADD CONSTRAINT exercise_set_circuit_resolution_check
    CHECK ((NOT circuit_skipped OR (NOT completed AND circuit_resolved_at IS NOT NULL
       AND weight IS NULL AND reps IS NULL AND rir IS NULL AND rpe IS NULL AND duration_seconds IS NULL
       AND distance_meters IS NULL AND added_weight_kg IS NULL AND assistance_weight_kg IS NULL AND notes IS NULL))
       AND (circuit_resolved_at IS NULL OR completed OR circuit_skipped));
