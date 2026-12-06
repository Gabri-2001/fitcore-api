-- V56: optional weekly origin + anchor on personal plan versions, independent relative positions.
-- Existing plans remain unscheduled; no backfill or changes to sessions.
ALTER TABLE workout_plans
 ADD COLUMN source_week_template_code varchar(120),
 ADD COLUMN source_week_template_version integer,
 ADD COLUMN cycle_anchor_date date,
 ADD CONSTRAINT workout_plan_week_origin_check CHECK (
    (source_week_template_code IS NULL AND source_week_template_version IS NULL AND cycle_anchor_date IS NULL)
    OR (source_week_template_code IS NOT NULL AND source_week_template_version IS NOT NULL
        AND source_week_template_version>=1 AND cycle_anchor_date IS NOT NULL)),
 ADD CONSTRAINT workout_plan_week_origin_fk FOREIGN KEY(source_week_template_code,source_week_template_version)
    REFERENCES workout_week_templates(code,template_version) ON DELETE RESTRICT;
ALTER TABLE workout_days ADD COLUMN week_position integer,
 ADD CONSTRAINT workout_day_week_position_check CHECK (week_position IS NULL OR (week_position BETWEEN 1 AND 7 AND day_type<>'REST')),
 ADD CONSTRAINT workout_day_week_position_unique UNIQUE(workout_plan_id,week_position);

-- Aggregate checks are deferred so that Hibernate can insert the parent before its days.
CREATE FUNCTION check_personal_week_schedule(plan_id bigint) RETURNS void LANGUAGE plpgsql AS $$
DECLARE scheduled boolean;
BEGIN
 SELECT cycle_anchor_date IS NOT NULL INTO scheduled FROM workout_plans WHERE id=plan_id;
 IF NOT FOUND THEN RETURN; END IF;
 IF EXISTS (SELECT 1 FROM workout_days WHERE workout_plan_id=plan_id AND (week_position IS NOT NULL)<>scheduled)
 THEN RAISE EXCEPTION 'Plan/day weekly schedule mismatch' USING ERRCODE='23514'; END IF;
 IF scheduled AND NOT EXISTS (SELECT 1 FROM workout_days WHERE workout_plan_id=plan_id)
 THEN RAISE EXCEPTION 'Scheduled plan must contain active positions' USING ERRCODE='23514'; END IF;
END $$;
CREATE FUNCTION validate_personal_week_schedule_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_TABLE_NAME='workout_plans' THEN
   PERFORM check_personal_week_schedule(NEW.id);
 ELSE
   IF TG_OP<>'DELETE' THEN PERFORM check_personal_week_schedule(NEW.workout_plan_id); END IF;
   IF TG_OP<>'INSERT' THEN PERFORM check_personal_week_schedule(OLD.workout_plan_id); END IF;
 END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER workout_plan_week_schedule_complete AFTER INSERT OR UPDATE ON workout_plans
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION validate_personal_week_schedule_change();
CREATE CONSTRAINT TRIGGER workout_day_week_schedule_complete AFTER INSERT OR UPDATE OR DELETE ON workout_days
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION validate_personal_week_schedule_change();
