-- V52: optional provenance and planned execution cues, independent of actual performance.
ALTER TABLE workout_days ADD COLUMN source_template_code varchar(120),
    ADD COLUMN source_template_version integer,
    ADD CONSTRAINT workout_day_template_origin_check CHECK (
        (source_template_code IS NULL AND source_template_version IS NULL) OR
        (source_template_code IS NOT NULL AND length(trim(source_template_code))>0
         AND source_template_version IS NOT NULL AND source_template_version>=1));
ALTER TABLE workout_exercises ADD COLUMN execution_instructions varchar(1000),
    ADD COLUMN requirement_notes varchar(500);
ALTER TABLE workout_session_exercises ADD COLUMN snapshot_execution_instructions varchar(1000),
    ADD COLUMN snapshot_requirement_notes varchar(500);
