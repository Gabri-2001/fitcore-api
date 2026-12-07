-- V55: internal coverage-improvement candidates, NOT professional approval.
-- Keep V50/V51 days and all V54 weekly version-1 definitions unchanged.
-- Distinct daily codes keep the existing 13-day selector and its version contract intact.
INSERT INTO workout_day_templates(code,template_version,name,day_type,experience_level,description,source_reference,created_at,updated_at)
SELECT s.code,1,s.name,t.day_type,t.experience_level,s.description,
       'FitCore V51 and V55; docs/weekly-program-audit-8d4.md',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
 ('fitcore-weekly-full-body-coverage','Cuerpo completo · cobertura ampliada','full-body',
  'Seis ejercicios base y una serie específica de gemelos, hombro lateral y zona media. Revisar tiempo y tolerancia.'),
 ('fitcore-weekly-upper-coverage','Tren superior · cobertura ampliada','upper',
  'Seis ejercicios base y una serie específica de hombro lateral y posterior. Revisar tiempo y tolerancia.')
) s(code,name,source_code,description)
JOIN workout_day_templates t ON t.code='fitcore-beginner-'||s.source_code AND t.template_version=2;

-- All base prescriptions and alternatives copied without modification; source definitions remain intact.
INSERT INTO workout_template_exercises(template_id,exercise_variant_id,exercise_order,option_order,sets,target_unit,
 target_min,target_max,counting_mode,target_rir_min,target_rir_max,rest_seconds,rationale,requirement_notes,created_at,updated_at)
SELECT target.id,x.exercise_variant_id,x.exercise_order,x.option_order,x.sets,x.target_unit,
 x.target_min,x.target_max,x.counting_mode,x.target_rir_min,x.target_rir_max,x.rest_seconds,x.rationale,x.requirement_notes,
 CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES ('fitcore-weekly-full-body-coverage','full-body'),('fitcore-weekly-upper-coverage','upper')) s(code,source_code)
JOIN workout_day_templates source ON source.code='fitcore-beginner-'||s.source_code AND source.template_version=2
JOIN workout_template_exercises x ON x.template_id=source.id
JOIN workout_day_templates target ON target.code=s.code AND target.template_version=1;

-- Reuse previously validated variants, alternatives and cues. One set per added accessory.
INSERT INTO workout_template_exercises(template_id,exercise_variant_id,exercise_order,option_order,sets,target_unit,
 target_min,target_max,counting_mode,target_rir_min,target_rir_max,rest_seconds,rationale,requirement_notes,created_at,updated_at)
SELECT target.id,x.exercise_variant_id,s.new_order,x.option_order,1,x.target_unit,
 x.target_min,x.target_max,x.counting_mode,x.target_rir_min,x.target_rir_max,x.rest_seconds,x.rationale,x.requirement_notes,
 CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
 ('fitcore-weekly-full-body-coverage',7,'lower',5),
 ('fitcore-weekly-full-body-coverage',8,'push',4),
 ('fitcore-weekly-full-body-coverage',9,'core',1),
 ('fitcore-weekly-upper-coverage',7,'push',4),
 ('fitcore-weekly-upper-coverage',8,'pull',3)
) s(code,new_order,source_code,source_order)
JOIN workout_day_templates source ON source.code='fitcore-beginner-'||s.source_code AND source.template_version=2
JOIN workout_template_exercises x ON x.template_id=source.id AND x.exercise_order=s.source_order
JOIN workout_day_templates target ON target.code=s.code AND target.template_version=1;

INSERT INTO workout_week_templates(code,template_version,name,description,experience_level,eligibility_rationale,
 source_reference,instructions,review_status,publication_status,created_at,updated_at)
SELECT w.code,2,w.name,w.description,w.experience_level,w.eligibility_rationale,
 'FitCore V54 and V55; docs/weekly-program-audit-8d4.md',
 CASE WHEN w.code='fitcore-beginner-week-upper-lower-4'
      THEN 'Cobertura específica adicional de hombro lateral y posterior. Revisar zona media, tiempo y recuperación; no aumentar frecuencia automáticamente.'
      ELSE 'Cobertura específica adicional de gemelos, hombro lateral y zona media. Revisar tiempo, material y tolerancia. No aumentar frecuencia automáticamente.'
      || CASE WHEN w.code='fitcore-beginner-week-strength-endurance'
          THEN ' Mantener el cardio prescrito y revisar la fatiga de piernas.' ELSE '' END
 END,
 'UNDER_REVIEW','INTERNAL',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_week_templates w
WHERE w.template_version=1 AND w.code IN ('fitcore-beginner-week-full-body-2','fitcore-beginner-week-full-body-3',
 'fitcore-beginner-week-upper-lower-4','fitcore-beginner-week-strength-endurance');

INSERT INTO workout_week_template_days(week_template_id,day_template_id,day_index,label,created_at,updated_at)
SELECT target.id,COALESCE(replacement.id,original.id),slot.day_index,slot.label,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_week_templates target
JOIN workout_week_templates source ON source.code=target.code AND source.template_version=1
JOIN workout_week_template_days slot ON slot.week_template_id=source.id
JOIN workout_day_templates original ON original.id=slot.day_template_id
LEFT JOIN workout_day_templates replacement ON replacement.template_version=1 AND replacement.code=CASE original.day_type
 WHEN 'FULL_BODY' THEN 'fitcore-weekly-full-body-coverage'
 WHEN 'UPPER' THEN 'fitcore-weekly-upper-coverage' ELSE NULL END
WHERE target.template_version=2 AND target.code IN ('fitcore-beginner-week-full-body-2','fitcore-beginner-week-full-body-3',
 'fitcore-beginner-week-upper-lower-4','fitcore-beginner-week-strength-endurance');

INSERT INTO workout_week_template_goals(week_template_id,goal)
SELECT target.id,g.goal
FROM workout_week_templates target
JOIN workout_week_templates source ON source.code=target.code AND source.template_version=1
JOIN workout_week_template_goals g ON g.week_template_id=source.id
WHERE target.template_version=2 AND target.code IN ('fitcore-beginner-week-full-body-2','fitcore-beginner-week-full-body-3',
 'fitcore-beginner-week-upper-lower-4','fitcore-beginner-week-strength-endurance');

DO $$
BEGIN
 IF (SELECT count(*) FROM workout_day_templates WHERE code IN ('fitcore-weekly-full-body-coverage','fitcore-weekly-upper-coverage') AND template_version=1)<>2
 OR (SELECT count(*) FROM workout_template_exercises x JOIN workout_day_templates t ON t.id=x.template_id
     WHERE t.code='fitcore-weekly-full-body-coverage' AND t.template_version=1 AND x.option_order=1)<>9
 OR (SELECT count(*) FROM workout_template_exercises x JOIN workout_day_templates t ON t.id=x.template_id
     WHERE t.code='fitcore-weekly-upper-coverage' AND t.template_version=1 AND x.option_order=1)<>8
 OR (SELECT count(*) FROM workout_week_templates WHERE code LIKE 'fitcore-beginner-week-%' AND template_version=2)<>4
 OR (SELECT count(*) FROM workout_week_template_days d JOIN workout_week_templates w ON w.id=d.week_template_id
     WHERE w.code LIKE 'fitcore-beginner-week-%' AND w.template_version=2)<>28
 OR (SELECT count(*) FROM workout_week_template_goals g JOIN workout_week_templates w ON w.id=g.week_template_id
     WHERE w.code LIKE 'fitcore-beginner-week-%' AND w.template_version=2)<>10
 THEN RAISE EXCEPTION 'V55 incomplete coverage candidates'; END IF;
END $$;
SET CONSTRAINTS ALL IMMEDIATE;
