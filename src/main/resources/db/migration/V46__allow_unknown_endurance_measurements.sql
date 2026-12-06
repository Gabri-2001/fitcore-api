-- Unknown measurements are NULL, not zero or guessed from planned targets.
ALTER TABLE endurance_activities ALTER COLUMN moving_seconds DROP NOT NULL,
    ALTER COLUMN distance_meters DROP NOT NULL;
ALTER TABLE endurance_activities DROP CONSTRAINT endurance_times_check;
ALTER TABLE endurance_activities ADD CONSTRAINT endurance_times_check
    CHECK (elapsed_seconds > 0 AND (moving_seconds IS NULL OR (moving_seconds > 0 AND elapsed_seconds >= moving_seconds)));
