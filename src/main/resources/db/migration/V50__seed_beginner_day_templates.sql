-- V50: internal version-1 beginner day definitions. No public selector or import.
-- Based on the audited V49 inventory and V38/V39/V40 decisions.
INSERT INTO workout_day_templates(code,template_version,name,day_type,experience_level,description,source_reference,created_at,updated_at)
SELECT 'fitcore-beginner-' || lower(replace(s.day_type,'_','-')),1,s.name,s.day_type,'BEGINNER',
       s.description,'FitCore docs/beginner-workout-day-templates.md; docs/beginner-template-catalog-audit-v49.md; V38/V39/V40; revision 2026-12-06',
       CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
    ('PUSH', 'Empuje general', 'Pecho, hombros y tríceps. Prioriza técnica y margen de esfuerzo.'),
    ('PULL', 'Tirón general', 'Espalda, deltoides posteriores y bíceps. Usa un agarre cómodo.'),
    ('LEGS', 'Piernas', 'Predominio de rodilla con trabajo de cadena posterior.'),
    ('UPPER', 'Tren superior', 'Trabajo de empuje y tirón con ejercicios accesibles.'),
    ('LOWER', 'Tren inferior equilibrado', 'Extensión de cadera, rodilla y estabilidad unilateral.'),
    ('FULL_BODY', 'Cuerpo completo', 'Opción inicial de fuerza general; considerar 2–3 días no consecutivos según tolerancia.'),
    ('ARMS', 'Brazos', 'Trabajo directo de bíceps y tríceps; considerar el trabajo indirecto de otros días.'),
    ('CORE', 'Zona media', 'Control del tronco, sin objetivos de pérdida de grasa localizada.'),
    ('CONDITIONING', 'Acondicionamiento sin impacto', 'Dos rondas cómodas sin saltos ni competición; reducir dificultad o rondas según tolerancia.'),
    ('REST', 'Descanso', 'Día sin actividad obligatoria. Paseo tranquilo opcional fuera de la prescripción.'),
    ('CARDIO', 'Cardio continuo', 'Caminata progresiva a ritmo conversacional en una superficie segura.'),
    ('MOBILITY', 'Movilidad general', 'Movilidad suave, controlada y sin dolor; una serie inicial por ejercicio.'),
    ('MIXED', 'Mixto fuerza y cardio', 'Calentamiento caminando, fuerza general y bicicleta estática para finalizar.')
) s(day_type,name,description);

INSERT INTO workout_template_exercises(template_id,exercise_variant_id,exercise_order,option_order,sets,target_unit,target_min,target_max,
    counting_mode,target_rir_min,target_rir_max,rest_seconds,rationale,requirement_notes,created_at,updated_at)
SELECT t.id,v.id,s.exercise_order,s.option_order,s.sets,s.target_unit,s.target_min,s.target_max,s.counting_mode,
    s.rir_min,s.rir_max,s.rest_seconds,s.rationale,s.requirements,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
    ('PUSH', 1, 1, 'chestPressMachinePronatedMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Máquina de press de pecho.'),
    ('PUSH', 1, 2, 'benchPressDumbbellFlatNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Mancuernas y banco plano estable.'),
    ('PUSH', 2, 1, 'benchPressDumbbellInclineNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Mancuernas y banco inclinado estable.'),
    ('PUSH', 2, 2, 'chestPressMachineInclinePronatedMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Máquina de press inclinado y discos compatibles.'),
    ('PUSH', 3, 1, 'overheadPressMachineSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Máquina de press de hombros.'),
    ('PUSH', 3, 2, 'overheadPressDumbbellSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Mancuernas y asiento o banco estable.'),
    ('PUSH', 4, 1, 'lateralRaiseMachineSeated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de elevación lateral.'),
    ('PUSH', 4, 2, 'lateralRaiseDumbbellStanding', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Mancuernas.'),
    ('PUSH', 5, 1, 'tricepsPushdownCableRope', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Polea y cuerda.'),
    ('PUSH', 5, 2, 'tricepsPushdownCableStraightBar', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Polea y barra recta.'),
    ('PULL', 1, 1, 'latPulldownNeutralMediumGripToChest', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Polea alta y agarre neutro compatible.'),
    ('PULL', 1, 2, 'latPulldownPronatedWideGripToChest', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Polea alta y barra; anchura cómoda, no extrema.'),
    ('PULL', 2, 1, 'seatedCableRowNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Polea de remo y agarre neutro.'),
    ('PULL', 2, 2, 'machineRowSelectorisedNeutralMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Máquina de remo selectorizada con agarre neutro.'),
    ('PULL', 3, 1, 'rearDeltFlyMachineSeated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de deltoide posterior.'),
    ('PULL', 3, 2, 'rearDeltFlyDumbbellChestSupportedIncline', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Mancuernas y banco inclinado con apoyo de pecho.'),
    ('PULL', 4, 1, 'bicepsCurlDumbbellStandingSupinated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Mancuernas.'),
    ('PULL', 4, 2, 'bicepsCurlEzBarStanding', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Barra Z y discos compatibles.'),
    ('LEGS', 1, 1, 'legPressMachineSelectorizedSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Prensa horizontal selectorizada.'),
    ('LEGS', 1, 2, 'legPressMachineMidFeet', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Prensa de discos y carga compatible.'),
    ('LEGS', 2, 1, 'legCurlMachineSeated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de curl femoral sentado.'),
    ('LEGS', 2, 2, 'legCurlMachineProne', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Máquina de curl femoral tumbado.'),
    ('LEGS', 3, 1, 'legExtensionMachineSeated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de extensión de piernas.'),
    ('LEGS', 4, 1, 'gluteBridgeBodyweightFloor', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Espacio de suelo cómodo.'),
    ('LEGS', 4, 2, 'hipThrustMachinePlateLoaded', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Máquina de hip thrust y discos compatibles.'),
    ('LEGS', 5, 1, 'standingCalfRaiseMachineStanding', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de gemelos de pie y discos compatibles.'),
    ('LEGS', 5, 2, 'standingCalfRaiseBodyweight', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Suelo estable; apoyo de manos si se necesita.'),
    ('UPPER', 1, 1, 'chestPressMachinePronatedMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Máquina de press de pecho.'),
    ('UPPER', 1, 2, 'benchPressDumbbellFlatNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Mancuernas y banco plano estable.'),
    ('UPPER', 2, 1, 'latPulldownNeutralMediumGripToChest', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Polea alta y agarre neutro compatible.'),
    ('UPPER', 2, 2, 'latPulldownPronatedWideGripToChest', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Polea alta y barra; anchura cómoda, no extrema.'),
    ('UPPER', 3, 1, 'seatedCableRowNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Polea de remo y agarre neutro.'),
    ('UPPER', 3, 2, 'machineRowSelectorisedNeutralMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Máquina de remo selectorizada con agarre neutro.'),
    ('UPPER', 4, 1, 'overheadPressMachineSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Máquina de press de hombros.'),
    ('UPPER', 4, 2, 'overheadPressDumbbellSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Mancuernas y asiento o banco estable.'),
    ('UPPER', 5, 1, 'bicepsCurlDumbbellStandingSupinated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Mancuernas.'),
    ('UPPER', 5, 2, 'bicepsCurlEzBarStanding', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Barra Z y discos compatibles.'),
    ('UPPER', 6, 1, 'tricepsPushdownCableRope', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Polea y cuerda.'),
    ('UPPER', 6, 2, 'tricepsPushdownCableStraightBar', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Polea y barra recta.'),
    ('LOWER', 1, 1, 'legPressMachineSelectorizedSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Prensa horizontal selectorizada.'),
    ('LOWER', 1, 2, 'legPressMachineMidFeet', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Prensa de discos y carga compatible.'),
    ('LOWER', 2, 1, 'hipThrustMachinePlateLoaded', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Máquina de hip thrust y discos compatibles.'),
    ('LOWER', 2, 2, 'gluteBridgeBodyweightFloor', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Espacio de suelo cómodo.'),
    ('LOWER', 3, 1, 'legCurlMachineSeated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de curl femoral sentado.'),
    ('LOWER', 3, 2, 'legCurlMachineProne', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Máquina de curl femoral tumbado.'),
    ('LOWER', 4, 1, 'lungeBodyweightReverse', 2, 'REPETITIONS', 6, 8, 'PER_SIDE', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Espacio estable; apoyo de equilibrio si se necesita.'),
    ('LOWER', 4, 2, 'airSquatBodyweight', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Alternativa bilateral si falta equilibrio; 8–12 repeticiones totales, no por lado.', 'Espacio estable; recorrido cómodo.'),
    ('LOWER', 5, 1, 'standingCalfRaiseMachineStanding', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de gemelos de pie y discos compatibles.'),
    ('LOWER', 5, 2, 'standingCalfRaiseBodyweight', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Sustituye a la opción principal; no se añade como ejercicio extra.', 'Suelo estable; apoyo de manos si se necesita.'),
    ('FULL_BODY', 1, 1, 'legPressMachineSelectorizedSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Prensa horizontal selectorizada.'),
    ('FULL_BODY', 2, 1, 'chestPressMachinePronatedMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Máquina de press de pecho.'),
    ('FULL_BODY', 3, 1, 'latPulldownNeutralMediumGripToChest', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Polea alta y agarre neutro compatible.'),
    ('FULL_BODY', 4, 1, 'legCurlMachineSeated', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Máquina de curl femoral sentado.'),
    ('FULL_BODY', 5, 1, 'seatedCableRowNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Polea de remo y agarre neutro.'),
    ('FULL_BODY', 6, 1, 'gluteBridgeBodyweightFloor', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Espacio de suelo cómodo.'),
    ('ARMS', 1, 1, 'bicepsCurlEzBarStanding', 2, 'REPETITIONS', 10, 12, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Barra Z y discos compatibles.'),
    ('ARMS', 2, 1, 'tricepsPushdownCableRope', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Polea y cuerda.'),
    ('ARMS', 3, 1, 'hammerCurlDumbbellStanding', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Mancuernas.'),
    ('ARMS', 4, 1, 'overheadTricepsExtensionCableRope', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 90, 'Técnica controlada y recorrido cómodo.', 'Polea y cuerda; omitir si la posición sobre cabeza no es cómoda.'),
    ('CORE', 1, 1, 'crunchBodyweight', 2, 'REPETITIONS', 10, 15, 'TOTAL', 3, 4, 60, 'Técnica controlada y recorrido cómodo.', 'Suelo cómodo.'),
    ('CORE', 2, 1, 'deadBugBodyweightAlternating', 2, 'REPETITIONS', 6, 8, 'PER_SIDE', 3, 4, 60, 'Técnica controlada y recorrido cómodo.', 'Suelo cómodo; completar ambos lados.'),
    ('CORE', 3, 1, 'plankBodyweightFront', 2, 'SECONDS', 15, 25, 'TOTAL', NULL, NULL, 60, 'Técnica controlada y recorrido cómodo.', 'Suelo cómodo.'),
    ('CORE', 4, 1, 'sidePlankBodyweightKneeBent', 2, 'SECONDS', 15, 20, 'PER_SIDE', NULL, NULL, 60, 'Técnica controlada y recorrido cómodo.', 'Suelo cómodo; completar ambos lados.'),
    ('CONDITIONING', 1, 1, 'airSquatBodyweight', 1, 'REPETITIONS', 8, 10, 'TOTAL', NULL, NULL, 0, 'Una serie por ronda, sin competir por tiempo; descanso gestionado por el circuito.', 'Espacio estable; recorrido cómodo.'),
    ('CONDITIONING', 2, 1, 'pushUpKneesBodyweight', 1, 'REPETITIONS', 5, 8, 'TOTAL', NULL, NULL, 0, 'Una serie por ronda, sin competir por tiempo; descanso gestionado por el circuito.', 'Suelo cómodo para manos y rodillas.'),
    ('CONDITIONING', 3, 1, 'gluteBridgeBodyweightFloor', 1, 'REPETITIONS', 10, 12, 'TOTAL', NULL, NULL, 0, 'Una serie por ronda, sin competir por tiempo; descanso gestionado por el circuito.', 'Espacio de suelo cómodo.'),
    ('CONDITIONING', 4, 1, 'standingCalfRaiseBodyweight', 1, 'REPETITIONS', 10, 15, 'TOTAL', NULL, NULL, 0, 'Una serie por ronda, sin competir por tiempo; descanso gestionado por el circuito.', 'Suelo estable; apoyo de manos si se necesita.'),
    ('MOBILITY', 1, 1, 'shoulderArmCirclesBodyweightStanding', 1, 'REPETITIONS', 12, 20, 'TOTAL', NULL, NULL, 30, '6–10 círculos en cada dirección; 12–20 en total, repartidos por igual.', 'Espacio libre alrededor de los brazos.'),
    ('MOBILITY', 2, 1, 'thoracicRotationBodyweightSideLying', 1, 'REPETITIONS', 6, 8, 'PER_SIDE', NULL, NULL, 30, 'Movimiento suave sin dolor; objetivo por cada lado.', 'Suelo cómodo; completar ambos lados.'),
    ('MOBILITY', 3, 1, 'hipRotation9090BodyweightSeated', 1, 'REPETITIONS', 6, 8, 'PER_SIDE', NULL, NULL, 30, 'Movimiento suave sin dolor; objetivo por cada lado.', 'Suelo cómodo; apoyo de manos según necesidad.'),
    ('MOBILITY', 4, 1, 'ankleDorsiflexionMobilityBodyweightWall', 1, 'REPETITIONS', 6, 10, 'PER_SIDE', NULL, NULL, 30, 'Movimiento suave sin dolor; objetivo por cada lado.', 'Pared estable; completar ambos lados.'),
    ('MIXED', 2, 1, 'legPressMachineSelectorizedSeated', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Prensa horizontal selectorizada.'),
    ('MIXED', 3, 1, 'chestPressMachinePronatedMediumGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 150, 'Técnica controlada y recorrido cómodo.', 'Máquina de press de pecho.'),
    ('MIXED', 4, 1, 'seatedCableRowNeutralGrip', 2, 'REPETITIONS', 8, 12, 'TOTAL', 3, 4, 120, 'Técnica controlada y recorrido cómodo.', 'Polea de remo y agarre neutro.')
) s(day_type,exercise_order,option_order,variant_code,sets,target_unit,target_min,target_max,counting_mode,rir_min,rir_max,rest_seconds,rationale,requirements)
JOIN workout_day_templates t ON t.code='fitcore-beginner-' || lower(replace(s.day_type,'_','-')) AND t.template_version=1
JOIN exercise_variants v ON v.code=s.variant_code AND v.active AND NOT v.requires_caution
JOIN exercises e ON e.id=v.exercise_id AND e.active AND e.default_unit=s.target_unit
WHERE (s.counting_mode='TOTAL' OR v.laterality IN ('UNILATERAL','ALTERNATING','ISO_LATERAL'))
AND ((s.day_type='MOBILITY')=(e.exercise_category='MOBILITY'));

INSERT INTO workout_template_cardio_blocks(template_id,block_order,modality,phase,intensity,duration_min_seconds,duration_max_seconds,
    target_distance_meters,instructions,created_at,updated_at)
SELECT t.id,s.block_order,s.modality,s.phase,s.intensity,s.min_seconds,s.max_seconds,NULL,s.instructions,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
    ('CARDIO',1,'WALK','WARM_UP','EASY',300,300,'Comienza a ritmo suave en una superficie segura.'),
    ('CARDIO',2,'WALK','MAIN','MODERATE',600,1200,'Ritmo que permita conversar; reduce duración si lo necesitas.'),
    ('CARDIO',3,'WALK','COOL_DOWN','EASY',300,300,'Reduce progresivamente el ritmo.'),
    ('MIXED',1,'WALK','WARM_UP','EASY',300,300,'Caminata suave antes del trabajo de fuerza.'),
    ('MIXED',5,'STATIONARY_BIKE','MAIN','MODERATE',600,900,'Bicicleta estática a ritmo conversacional.'),
    ('MIXED',6,'STATIONARY_BIKE','COOL_DOWN','EASY',300,300,'Reduce resistencia y ritmo progresivamente.')
) s(day_type,block_order,modality,phase,intensity,min_seconds,max_seconds,instructions)
JOIN workout_day_templates t ON t.code='fitcore-beginner-' || lower(replace(s.day_type,'_','-')) AND t.template_version=1;

INSERT INTO workout_template_circuits(template_id,name,first_exercise_order,last_exercise_order,rounds,transition_rest_seconds,round_rest_seconds,instructions,created_at,updated_at)
SELECT id,'Circuito de cuerpo completo',1,4,2,60,120,'Ritmo cómodo; descansa más si lo necesitas. Una ronda puede servir de adaptación.',CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM workout_day_templates WHERE code='fitcore-beginner-conditioning' AND template_version=1;

-- Fail the entire migration if a reference was lost in the catalogue join.
DO $$
DECLARE n integer;
BEGIN
    SELECT count(*) INTO n FROM workout_day_templates WHERE code LIKE 'fitcore-beginner-%' AND template_version=1;
    IF n<>13 THEN RAISE EXCEPTION 'V50 expected 13 templates, got %',n; END IF;
    SELECT count(*) INTO n FROM workout_template_exercises x JOIN workout_day_templates t ON t.id=x.template_id
        WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=1;
    IF n<>74 THEN RAISE EXCEPTION 'V50 expected 74 exercise options, got %',n; END IF;
    SELECT count(*) INTO n FROM workout_template_exercises x JOIN workout_day_templates t ON t.id=x.template_id
        WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=1 AND x.option_order=1;
    IF n<>50 THEN RAISE EXCEPTION 'V50 expected 50 primary exercise slots, got %',n; END IF;
    SELECT count(*) INTO n FROM workout_template_cardio_blocks x JOIN workout_day_templates t ON t.id=x.template_id
        WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=1;
    IF n<>6 THEN RAISE EXCEPTION 'V50 expected 6 cardio blocks, got %',n; END IF;
    SELECT count(*) INTO n FROM workout_template_circuits x JOIN workout_day_templates t ON t.id=x.template_id
        WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=1;
    IF n<>1 THEN RAISE EXCEPTION 'V50 expected one circuit, got %',n; END IF;
    IF EXISTS (
        SELECT t.id FROM workout_day_templates t
        LEFT JOIN (
            SELECT template_id,exercise_order AS step FROM workout_template_exercises WHERE option_order=1
            UNION ALL
            SELECT template_id,block_order FROM workout_template_cardio_blocks
        ) s ON s.template_id=t.id
        WHERE t.code LIKE 'fitcore-beginner-%' AND t.template_version=1
        GROUP BY t.id,t.day_type
        HAVING (t.day_type='REST' AND count(s.step)<>0)
          OR (t.day_type<>'REST' AND (count(s.step)=0 OR min(s.step)<>1 OR max(s.step)<>count(s.step)
             OR count(DISTINCT s.step)<>count(s.step)))
    ) THEN RAISE EXCEPTION 'V50 invalid combined step order'; END IF;
END $$;
