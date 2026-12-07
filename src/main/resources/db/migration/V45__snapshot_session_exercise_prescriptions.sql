-- Preserve new session prescriptions; existing records keep their legacy linked-plan behavior.
ALTER TABLE workout_session_exercises
    ADD COLUMN has_prescription_snapshot boolean NOT NULL DEFAULT false,
    ADD COLUMN snapshot_exercise_order integer,
    ADD COLUMN snapshot_sets integer,
    ADD COLUMN snapshot_reps integer,
    ADD COLUMN snapshot_reps_max integer,
    ADD COLUMN snapshot_duration_seconds integer,
    ADD COLUMN snapshot_duration_max_seconds integer,
    ADD COLUMN snapshot_rir_min integer,
    ADD COLUMN snapshot_rir_max integer,
    ADD COLUMN snapshot_distance_meters numeric(12,2),
    ADD COLUMN snapshot_rest_seconds integer;
