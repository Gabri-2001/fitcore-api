-- V54: six internal candidates, pinned to V51 daily definition version 2.
-- No copies of exercise prescriptions, no plan/session writes, no public exposure.
INSERT INTO workout_week_templates(code,template_version,name,description,experience_level,
    eligibility_rationale,source_reference,instructions,review_status,publication_status,created_at,updated_at)
SELECT 'fitcore-beginner-week-' || s.code,1,s.name,s.description,'BEGINNER',
    s.eligibility,'FitCore docs/weekly-program-design-8a.md; docs/beginner-week-programs-v54.md; daily definitions V51',
    s.instructions,'UNDER_REVIEW','INTERNAL',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
    ('full-body-2','Cuerpo completo · 2 días',
     'Dos sesiones de fuerza general no consecutivas, con tiempo para practicar y recuperarse.',
     'Candidato de iniciación o vuelta gradual; confirmar equipamiento, tolerancia y duración.',
     'Conserva el margen de esfuerzo de las prescripciones. Revisa cobertura específica de gemelos, hombro lateral y zona media antes de recomendarlo como programa completo.'),
    ('full-body-3','Cuerpo completo · 3 días',
     'Tres sesiones de fuerza general no consecutivas; aumenta la frecuencia respecto a dos días.',
     'Candidato para quien ya tolera dos sesiones y dispone de tiempo y recuperación suficientes.',
     'No aumentar automáticamente de dos a tres sesiones. Revisar la respuesta al volumen y la cobertura específica de gemelos, hombro lateral y zona media.'),
    ('upper-lower-4','Tren superior e inferior · 4 días',
     'Dos sesiones de tren superior y dos de tren inferior, con separación entre estímulos similares.',
     'Candidato con experiencia básica y tolerancia demostrada a la frecuencia; no asignar solo por disponibilidad.',
     'Revisar el trabajo específico de hombros y zona media y la recuperación entre sesiones consecutivas.'),
    ('strength-endurance','Fuerza y resistencia',
     'Dos sesiones de cuerpo completo y dos sesiones de caminata progresiva.',
     'Candidato de condición física general con equipamiento de fuerza y superficie segura para caminar.',
     'Mantén las caminatas en la intensidad prescrita; revisa la fatiga de piernas. El cardio previsto es una dosis inicial, no una meta poblacional completa.'),
    ('conditioning','Acondicionamiento general',
     'Dos circuitos sin impacto y una sesión de caminata, separados por descanso.',
     'Candidato de acondicionamiento inicial con suelo cómodo, espacio de pie y superficie segura para caminar.',
     'Completa las rondas sin competir por tiempo; revisa tolerancia. El circuito carece de tirón y no sustituye un programa integral de fuerza.'),
    ('cardio-mobility','Cardio y movilidad',
     'Tres caminatas y dos sesiones de movilidad suave.',
     'Candidato para iniciar actividad aeróbica y movilidad; requiere una superficie segura, suelo cómodo, espacio de pie y pared estable.',
     'La caminata y la movilidad se contabilizan por separado. Es un punto de partida y no sustituye el fortalecimiento muscular.')
) s(code,name,description,eligibility,instructions);

INSERT INTO workout_week_template_days(week_template_id,day_template_id,day_index,created_at,updated_at)
SELECT w.id,d.id,slot.position::integer,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
    ('full-body-2', ARRAY['full-body','rest','rest','full-body','rest','rest','rest']),
    ('full-body-3', ARRAY['full-body','rest','full-body','rest','full-body','rest','rest']),
    ('upper-lower-4', ARRAY['upper','lower','rest','upper','lower','rest','rest']),
    ('strength-endurance', ARRAY['full-body','cardio','rest','full-body','cardio','rest','rest']),
    ('conditioning', ARRAY['conditioning','rest','cardio','rest','conditioning','rest','rest']),
    ('cardio-mobility', ARRAY['cardio','mobility','cardio','rest','cardio','mobility','rest'])
) s(code,days)
CROSS JOIN LATERAL unnest(s.days) WITH ORDINALITY AS slot(day_code,position)
JOIN workout_week_templates w ON w.code='fitcore-beginner-week-' || s.code AND w.template_version=1
JOIN workout_day_templates d ON d.code='fitcore-beginner-' || slot.day_code AND d.template_version=2;

INSERT INTO workout_week_template_goals(week_template_id,goal)
SELECT w.id,s.goal
FROM (VALUES
    ('full-body-2','GENERAL_STRENGTH'),('full-body-2','GENERAL_FITNESS'),
    ('full-body-3','GENERAL_STRENGTH'),('full-body-3','GENERAL_FITNESS'),('full-body-3','HYPERTROPHY'),
    ('upper-lower-4','GENERAL_STRENGTH'),('upper-lower-4','HYPERTROPHY'),
    ('strength-endurance','GENERAL_STRENGTH'),('strength-endurance','AEROBIC_ENDURANCE'),('strength-endurance','GENERAL_FITNESS'),
    ('conditioning','CONDITIONING'),('conditioning','GENERAL_FITNESS'),
    ('cardio-mobility','AEROBIC_ENDURANCE'),('cardio-mobility','MOBILITY'),('cardio-mobility','GENERAL_FITNESS')
) s(code,goal)
JOIN workout_week_templates w ON w.code='fitcore-beginner-week-' || s.code AND w.template_version=1;

-- Fail atomically if a referenced daily definition or program was lost in the joins.
DO $$
BEGIN
    IF (SELECT count(*) FROM workout_week_templates WHERE code LIKE 'fitcore-beginner-week-%' AND template_version=1)<>6
       OR (SELECT count(*) FROM workout_week_template_days s JOIN workout_week_templates w ON w.id=s.week_template_id
           WHERE w.code LIKE 'fitcore-beginner-week-%' AND w.template_version=1)<>42
       OR (SELECT count(*) FROM workout_week_template_goals g JOIN workout_week_templates w ON w.id=g.week_template_id
           WHERE w.code LIKE 'fitcore-beginner-week-%' AND w.template_version=1)<>15
       THEN RAISE EXCEPTION 'V54 incomplete weekly library'; END IF;
    IF EXISTS (
        SELECT 1 FROM workout_week_template_days s JOIN workout_week_templates w ON w.id=s.week_template_id
        JOIN workout_day_templates d ON d.id=s.day_template_id
        WHERE w.code LIKE 'fitcore-beginner-week-%' AND w.template_version=1 AND d.template_version<>2
    ) THEN RAISE EXCEPTION 'V54 invalid daily version'; END IF;
END $$;
-- Execute V53 deferred aggregate checks now, within the migration transaction.
SET CONSTRAINTS ALL IMMEDIATE;
