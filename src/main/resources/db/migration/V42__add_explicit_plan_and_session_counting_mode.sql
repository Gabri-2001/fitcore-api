-- V42: historical counts remain TOTAL. Session mode is a snapshot.
ALTER TABLE workout_exercises ADD COLUMN counting_mode varchar(24) NOT NULL DEFAULT 'TOTAL'
 CHECK (counting_mode IN ('TOTAL','PER_SIDE'));
ALTER TABLE workout_session_exercises ADD COLUMN counting_mode varchar(24) NOT NULL DEFAULT 'TOTAL'
 CHECK (counting_mode IN ('TOTAL','PER_SIDE'));
