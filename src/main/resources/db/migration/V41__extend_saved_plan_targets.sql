-- V41: optional upper limits and planned RIR. Existing reps/seconds remain fixed
-- targets when the corresponding upper limit is null; otherwise they are minima.
-- No rewrite of old plans or performed logs.
ALTER TABLE workout_exercises
 ADD COLUMN reps_max integer,
 ADD COLUMN target_duration_max_seconds integer,
 ADD COLUMN target_rir_min integer,
 ADD COLUMN target_rir_max integer;
ALTER TABLE workout_exercises ADD CONSTRAINT workout_exercises_rep_range_check
 CHECK (reps_max IS NULL OR (reps IS NOT NULL AND reps > 0 AND
        reps_max >= reps AND target_duration_seconds IS NULL AND target_duration_max_seconds IS NULL));
ALTER TABLE workout_exercises ADD CONSTRAINT workout_exercises_time_range_check
 CHECK (target_duration_max_seconds IS NULL OR (target_duration_seconds IS NOT NULL
        AND target_duration_seconds > 0 AND target_duration_max_seconds >= target_duration_seconds
        AND reps IS NULL AND reps_max IS NULL));
ALTER TABLE workout_exercises ADD CONSTRAINT workout_exercises_planned_rir_check
 CHECK ((target_rir_min IS NULL AND target_rir_max IS NULL) OR
        (target_rir_min IS NOT NULL AND target_rir_max IS NOT NULL
        AND reps IS NOT NULL AND reps > 0 AND target_duration_seconds IS NULL
        AND target_rir_min BETWEEN 0 AND 10 AND target_rir_max BETWEEN target_rir_min AND 10));
