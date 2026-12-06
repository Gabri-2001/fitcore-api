-- V38: gentle joint mobility, not resistance-training volume or rehabilitation.
ALTER TABLE exercises DROP CONSTRAINT IF EXISTS exercises_movement_pattern_check;
ALTER TABLE exercises ADD CONSTRAINT exercises_movement_pattern_check
 CHECK (movement_pattern IN (
        'HORIZONTAL_PUSH',
        'VERTICAL_PUSH',
        'HORIZONTAL_PULL',
        'VERTICAL_PULL',
        'SQUAT',
        'HIP_HINGE',
        'LUNGE',
        'HIP_EXTENSION',
        'HIP_ABDUCTION',
        'HIP_ADDUCTION',
        'HIP_ROTATION',
        'KNEE_EXTENSION',
        'KNEE_FLEXION',
        'ELBOW_FLEXION',
        'ELBOW_EXTENSION',
        'SHOULDER_ABDUCTION',
        'SHOULDER_FLEXION',
        'SHOULDER_CIRCUMDUCTION',
        'SHOULDER_HORIZONTAL_ABDUCTION',
        'SHOULDER_EXTERNAL_ROTATION',
        'SHOULDER_INTERNAL_ROTATION',
        'SCAPULAR_PROTRACTION',
        'SCAPULAR_UPWARD_ROTATION',
        'SCAPULAR_ELEVATION',
        'SCAPULAR_RETRACTION_DEPRESSION',
        'ANKLE_PLANTAR_FLEXION',
        'ANKLE_DORSIFLEXION',
        'TRUNK_FLEXION',
        'HIP_TRUNK_FLEXION',
        'TRUNK_ROTATION',
        'ANTI_EXTENSION',
        'ANTI_ROTATION',
        'ANTI_LATERAL_FLEXION',
        'WRIST_FLEXION',
        'WRIST_EXTENSION',
        'FOREARM_ROTATION',
        'WRIST_FLEXION_EXTENSION',
        'GRIP_ISOMETRIC',
        'CARRY',
        'ISOLATION',
        'FULL_BODY_CONDITIONING'
 ));

INSERT INTO exercises(code,name,exercise_category,main_muscle_group,movement_pattern,
 description,calories_estimation_type,default_unit,active,created_at,updated_at)
VALUES
 ('shoulderArmCircles','Círculos de hombros','MOBILITY','SHOULDERS','SHOULDER_CIRCUMDUCTION',
 'De pie, brazos cómodos; realizar círculos pequeños y controlados en ambos sentidos, sin dolor ni carga.','NONE','REPETITIONS',true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
 ('thoracicRotation','Rotación torácica','MOBILITY','CORE','TRUNK_ROTATION',
 'Tumbado de lado con rodillas flexionadas, abrir el brazo superior y girar suavemente el tórax; mantener las rodillas juntas sin forzar.','NONE','REPETITIONS',true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
 ('hipRotation9090','Movilidad de cadera 90/90','MOBILITY','GLUTES','HIP_ROTATION',
 'Sentado con ambas rodillas flexionadas y manos apoyadas si es necesario; alternar la rotación de caderas en rango cómodo sin forzar.','NONE','REPETITIONS',true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP),
 ('ankleDorsiflexionMobility','Movilidad de tobillo hacia pared','MOBILITY','CALVES','ANKLE_DORSIFLEXION',
 'Con un pie delante de una pared, llevar suavemente la rodilla hacia delante sin levantar el talón; ajustar distancia y repetir con el otro lado.','NONE','REPETITIONS',true,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP);

INSERT INTO exercise_variants(code,name,exercise_id,equipment,grip_type,grip_width,bench_angle,
 body_position,laterality,trajectory,support_type,stance_type,attachment_type,shoulder_position,
 foot_placement,knee_position,contraction_type,requires_caution,active,primary_focus,practicality,
 resistance_source,required_facility,allows_added_weight,allows_assistance,is_default,
 focus_description,focus_evidence_type,focus_evidence_level,created_at,updated_at)
SELECT x.code,x.name,e.id,'BODYWEIGHT','NO_SPECIFIC_GRIP','NOT_APPLICABLE','NOT_APPLICABLE',
 x.body_position,x.laterality,x.trajectory,x.support_type,'NOT_APPLICABLE','NO_ATTACHMENT',
 'NOT_APPLICABLE','NOT_APPLICABLE',x.knee_position,'DYNAMIC',false,true,'MOBILITY_CONTROL','COMMON',
 'BODYWEIGHT',x.facility,false,false,true,e.description,'BIOMECHANICAL_INFERENCE','LOW',
 CURRENT_TIMESTAMP,CURRENT_TIMESTAMP
FROM (VALUES
 ('shoulderArmCirclesBodyweightStanding','Círculos de hombros de pie','shoulderArmCircles','STANDING','BILATERAL','ARC','FREE','NOT_APPLICABLE','NONE'),
 ('thoracicRotationBodyweightSideLying','Rotación torácica tumbado de lado','thoracicRotation','SIDE_LYING','UNILATERAL','ROTATIONAL','FLOOR_SUPPORTED','FLEXED','NONE'),
 ('hipRotation9090BodyweightSeated','Rotaciones de cadera 90/90 sentado','hipRotation9090','SEATED','ALTERNATING','ROTATIONAL','FLOOR_SUPPORTED','FLEXED','NONE'),
 ('ankleDorsiflexionMobilityBodyweightWall','Movilidad de tobillo con pared','ankleDorsiflexionMobility','STANDING','UNILATERAL','HORIZONTAL','FREE','FLEXED','WALL')
) x(code,name,exercise_code,body_position,laterality,trajectory,support_type,knee_position,facility)
JOIN exercises e ON e.code=x.exercise_code;
-- Navigation regions are not strength stimulus; no fabricated activation weights.
