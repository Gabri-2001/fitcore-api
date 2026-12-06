-- V51: a new immutable version of all 13 internal beginner definitions.
-- V50 version 1 remains intact. No changes to plans or session data.
INSERT INTO workout_day_templates(code,template_version,name,day_type,experience_level,description,source_reference,created_at,updated_at)
SELECT code,2,name,day_type,experience_level,description,
       'FitCore V50; docs/beginner-template-equipment-v51.md; equipment alternatives revision',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_day_templates WHERE code LIKE 'fitcore-beginner-%' AND template_version=1;

INSERT INTO workout_template_exercises(template_id,exercise_variant_id,exercise_order,option_order,sets,target_unit,target_min,target_max,
    counting_mode,target_rir_min,target_rir_max,rest_seconds,rationale,requirement_notes,created_at,updated_at)
SELECT t.id,x.exercise_variant_id,x.exercise_order,x.option_order,x.sets,x.target_unit,x.target_min,x.target_max,
    x.counting_mode,x.target_rir_min,x.target_rir_max,x.rest_seconds,x.rationale,x.requirement_notes,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_template_exercises x JOIN workout_day_templates old ON old.id=x.template_id
JOIN workout_day_templates t ON t.code=old.code AND t.template_version=2
WHERE old.code LIKE 'fitcore-beginner-%' AND old.template_version=1;

INSERT INTO workout_template_exercises(template_id,exercise_variant_id,exercise_order,option_order,sets,target_unit,target_min,target_max,
    counting_mode,target_rir_min,target_rir_max,rest_seconds,rationale,requirement_notes,created_at,updated_at)
SELECT t.id,v.id,s.step,s.option_no,p.sets,'REPETITIONS',s.min_reps,s.max_reps,s.counting_mode,
    p.target_rir_min,p.target_rir_max,p.rest_seconds,
    CASE WHEN s.counting_mode='PER_SIDE' THEN 'Alternativa de equipamiento; completar ambos lados con técnica controlada.'
         ELSE 'Alternativa de equipamiento; ajustar la dificultad y conservar margen de esfuerzo.' END,
    s.requirements,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
    ('PUSH', 1, 3, 'pushUpKneesBodyweight', 5, 8, 'TOTAL', 'Suelo cómodo para manos y rodillas.'),
    ('PUSH', 3, 3, 'overheadPressDumbbellStanding', 8, 12, 'TOTAL', 'Mancuernas y espacio de pie.'),
    ('PULL', 2, 3, 'oneArmDumbbellRowChestSupportedIncline', 8, 12, 'PER_SIDE', 'Mancuerna y banco inclinado con apoyo torácico.'),
    ('LEGS', 1, 3, 'airSquatBodyweight', 8, 12, 'TOTAL', 'Espacio estable de pie.'),
    ('LEGS', 2, 3, 'legCurlBandStandingSingleLeg', 10, 15, 'PER_SIDE', 'Banda, anclaje bajo seguro y apoyo estable.'),
    ('UPPER', 1, 3, 'pushUpKneesBodyweight', 5, 8, 'TOTAL', 'Suelo cómodo para manos y rodillas.'),
    ('UPPER', 3, 3, 'oneArmDumbbellRowChestSupportedIncline', 8, 12, 'PER_SIDE', 'Mancuerna y banco inclinado con apoyo torácico.'),
    ('UPPER', 4, 3, 'overheadPressDumbbellStanding', 8, 12, 'TOTAL', 'Mancuernas y espacio de pie.'),
    ('LOWER', 3, 3, 'legCurlBandStandingSingleLeg', 10, 15, 'PER_SIDE', 'Banda, anclaje bajo seguro y apoyo estable.'),
    ('FULL_BODY', 1, 2, 'airSquatBodyweight', 8, 12, 'TOTAL', 'Espacio estable de pie.'),
    ('FULL_BODY', 2, 2, 'benchPressDumbbellFlatNeutralGrip', 8, 12, 'TOTAL', 'Mancuernas y banco plano.'),
    ('FULL_BODY', 2, 3, 'pushUpKneesBodyweight', 5, 8, 'TOTAL', 'Suelo cómodo para manos y rodillas.'),
    ('FULL_BODY', 3, 2, 'latPulldownPronatedWideGripToChest', 8, 12, 'TOTAL', 'Polea alta y barra; agarre cómodo, no extremo.'),
    ('FULL_BODY', 4, 2, 'legCurlMachineProne', 10, 15, 'TOTAL', 'Máquina de curl femoral tumbado.'),
    ('FULL_BODY', 4, 3, 'legCurlBandStandingSingleLeg', 10, 15, 'PER_SIDE', 'Banda, anclaje bajo seguro y apoyo estable.'),
    ('FULL_BODY', 5, 2, 'machineRowSelectorisedNeutralMediumGrip', 8, 12, 'TOTAL', 'Máquina de remo neutro.'),
    ('FULL_BODY', 5, 3, 'oneArmDumbbellRowChestSupportedIncline', 8, 12, 'PER_SIDE', 'Mancuerna y banco inclinado con apoyo torácico.'),
    ('FULL_BODY', 6, 2, 'hipThrustMachinePlateLoaded', 10, 15, 'TOTAL', 'Máquina de hip thrust y discos compatibles.'),
    ('ARMS', 1, 2, 'bicepsCurlDumbbellStandingSupinated', 10, 12, 'TOTAL', 'Mancuernas y espacio de pie.'),
    ('ARMS', 2, 2, 'tricepsPushdownCableStraightBar', 10, 15, 'TOTAL', 'Polea alta y barra recta.'),
    ('ARMS', 3, 2, 'hammerCurlCableRopeStanding', 10, 15, 'TOTAL', 'Polea baja y cuerda.'),
    ('ARMS', 4, 2, 'overheadTricepsExtensionDumbbellSeated', 10, 15, 'TOTAL', 'Mancuerna y asiento estable; posición cómoda.'),
    ('MIXED', 2, 2, 'airSquatBodyweight', 8, 12, 'TOTAL', 'Espacio estable de pie.'),
    ('MIXED', 3, 2, 'benchPressDumbbellFlatNeutralGrip', 8, 12, 'TOTAL', 'Mancuernas y banco plano.'),
    ('MIXED', 3, 3, 'pushUpKneesBodyweight', 5, 8, 'TOTAL', 'Suelo cómodo para manos y rodillas.'),
    ('MIXED', 4, 2, 'machineRowSelectorisedNeutralMediumGrip', 8, 12, 'TOTAL', 'Máquina de remo neutro.'),
    ('MIXED', 4, 3, 'oneArmDumbbellRowChestSupportedIncline', 8, 12, 'PER_SIDE', 'Mancuerna y banco inclinado con apoyo torácico.')
) s(day_type,step,option_no,variant_code,min_reps,max_reps,counting_mode,requirements)
JOIN workout_day_templates t ON t.code='fitcore-beginner-' || lower(replace(s.day_type,'_','-')) AND t.template_version=2
JOIN workout_template_exercises p ON p.template_id=t.id AND p.exercise_order=s.step AND p.option_order=1
JOIN exercise_variants v ON v.code=s.variant_code AND v.active AND NOT v.requires_caution
JOIN exercises e ON e.id=v.exercise_id AND e.active AND e.default_unit='REPETITIONS'
WHERE s.counting_mode='TOTAL' OR v.laterality IN ('UNILATERAL','ALTERNATING','ISO_LATERAL');

INSERT INTO workout_template_cardio_blocks(template_id,block_order,modality,phase,intensity,duration_min_seconds,duration_max_seconds,
    target_distance_meters,instructions,created_at,updated_at)
SELECT t.id,x.block_order,x.modality,x.phase,x.intensity,x.duration_min_seconds,x.duration_max_seconds,
    x.target_distance_meters,x.instructions,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_template_cardio_blocks x JOIN workout_day_templates old ON old.id=x.template_id
JOIN workout_day_templates t ON t.code=old.code AND t.template_version=2
WHERE old.code LIKE 'fitcore-beginner-%' AND old.template_version=1;

INSERT INTO workout_template_circuits(template_id,name,first_exercise_order,last_exercise_order,rounds,transition_rest_seconds,round_rest_seconds,
    instructions,created_at,updated_at)
SELECT t.id,x.name,x.first_exercise_order,x.last_exercise_order,x.rounds,x.transition_rest_seconds,x.round_rest_seconds,
    x.instructions,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_template_circuits x JOIN workout_day_templates old ON old.id=x.template_id
JOIN workout_day_templates t ON t.code=old.code AND t.template_version=2
WHERE old.code LIKE 'fitcore-beginner-%' AND old.template_version=1;

DO $$
BEGIN
    IF (SELECT count(*) FROM workout_day_templates WHERE code LIKE 'fitcore-beginner-%' AND template_version=2)<>13
        OR (SELECT count(*) FROM workout_template_exercises x JOIN workout_day_templates t ON t.id=x.template_id
            WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=2)<>101
        OR (SELECT count(*) FROM workout_template_exercises x JOIN workout_day_templates t ON t.id=x.template_id
            WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=2 AND x.option_order=1)<>50
        OR (SELECT count(*) FROM workout_template_cardio_blocks x JOIN workout_day_templates t ON t.id=x.template_id
            WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=2)<>6
        OR (SELECT count(*) FROM workout_template_circuits x JOIN workout_day_templates t ON t.id=x.template_id
            WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=2)<>1
        THEN RAISE EXCEPTION 'V51 incomplete template copy or missing catalogue variant'; END IF;
    IF EXISTS (SELECT x.template_id,x.exercise_order FROM workout_template_exercises x
       JOIN workout_day_templates t ON t.id=x.template_id WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=2
       GROUP BY x.template_id,x.exercise_order HAVING min(x.option_order)<>1 OR max(x.option_order)<>count(*))
       THEN RAISE EXCEPTION 'V51 noncontiguous alternative order'; END IF;
END $$;
