# FitCore — Auditoría de plantillas de día para principiantes (v0.1)
 
Estado: propuesta deportiva revisada documentalmente y contrastada con las migraciones V3–V36 de la rama de desarrollo en 847d7f5fb2bed2361b24b21a357a115a0585772b. No es una funcionalidad activa ni una prescripción clínica. Pendiente de comprobación contra PostgreSQL migrado, revisión profesional del contenido y diseño del modelo/API. No contiene nuevas altas de catálogo.
 
## 1. Principios
- Población: adultos sanos que empiezan a entrenar; no presupone capacidad, peso, sexo, ni experiencia previa. Ante dolor, síntomas o limitaciones relevantes, adaptar o derivar a un profesional.
- Priorizar adherencia, técnica, recorrido cómodo, estabilidad, ejercicios conocidos y progresión gradual. No obligar a realizar sentadillas/peso muerto con barra, dominadas, saltos o series al fallo.
- Fuerza inicial: 2 series de trabajo por ejercicio (una si necesita adaptación); añadir una tercera posteriormente si se tolera. En general 8–12 repeticiones, 10–15 en aislamientos, RIR orientativo 3–4 al inicio (no exigir al principiante estimarlo con precisión). Sin pesos absolutos ni porcentajes de 1RM obligatorios.
- Descanso: 120–180 s en movimientos compuestos; 60–120 s en aislamientos, más si se necesita. Calentamiento general 5–10 min y series de aproximación ligeras según necesidad; no contar como series de trabajo.
- Progresión doble: al alcanzar el extremo superior de repeticiones en todas las series con técnica y margen adecuados durante dos sesiones, subir la carga con el incremento disponible más pequeño; volver al extremo inferior. No subir carga si hay dolor o pérdida de control.
- Inicio recomendado: 2–3 sesiones de cuerpo completo no consecutivas, con recuperación según tolerancia; no recomendar automáticamente PPL de seis días a principiantes. Las 13 categorías son opciones de sesiones, no una semana completa. Una sesión aislada no cubre por sí sola todas las necesidades de actividad física.
- Cardio inicial moderado mediante prueba del habla (puede conversar); empezar por bloques cortos si es necesario. Sin HIIT obligatorio.
- Las variantes se eligen por código persistente de ExerciseVariant; el nombre es informativo. Una alternativa sustituye a su principal, nunca se suma automáticamente. Comprobar equipamiento y apoyos (banco, pared, barra, etc.) aunque el catálogo no los declare todos.
- Las rutinas son diseños FitCore fundamentados en principios generales, no rutinas literales de las fuentes.
 
## 2. Convenciones de las tablas
Orden = orden de ejecución. Series x rango de repeticiones o segundos. Descanso en segundos entre series. Todas las series de fuerza son de trabajo. Las referencias V indican la migración donde se introduce el código (no garantizan por sí solas su estado en una BD concreta). Para variantes alternas se especifica total o por lado; confirmar semántica en el modelo antes de implementar. Los códigos de actividad de resistencia no son ExerciseVariant.
 
## 3. Plantillas propuestas
 
### PUSH — Empuje general (10 series)
| Orden | Ejercicio / código | Objetivo | Descanso | Alternativa |
|---|---|---|---|---|
| 1 | Press de pecho en máquina, prono medio — `chestPressMachinePronatedMediumGrip` (V9) | 2 x 8–12 | 150 | `benchPressDumbbellFlatNeutralGrip` (V6; banco) |
| 2 | Press inclinado con mancuernas, neutro — `benchPressDumbbellInclineNeutralGrip` (V20; banco) | 2 x 8–12 | 150 | `chestPressMachineInclinePronatedMediumGrip` (V20) |
| 3 | Press hombros sentado en máquina — `overheadPressMachineSeated` (V22) | 2 x 8–12 | 120 | `overheadPressDumbbellSeated` (V22; asiento/banco) |
| 4 | Elevación lateral sentado en máquina — `lateralRaiseMachineSeated` (V22) | 2 x 10–15 | 90 | `lateralRaiseDumbbellStanding` (V4) |
| 5 | Tríceps en polea con cuerda — `tricepsPushdownCableRope` (V4) | 2 x 10–15 | 90 | `tricepsPushdownCableStraightBar` (V23) |
 
### PULL — Tirón general (8 series)
| Orden | Ejercicio / código | Objetivo | Descanso | Alternativa |
|---|---|---|---|---|
| 1 | Jalón neutro medio al pecho — `latPulldownNeutralMediumGripToChest` (V6) | 2 x 8–12 | 150 | `latPulldownPronatedWideGripToChest` (V4; ancho cómodo, no extremo) |
| 2 | Remo sentado en polea neutro — `seatedCableRowNeutralGrip` (V4) | 2 x 8–12 | 150 | `machineRowSelectorisedNeutralMediumGrip` (V21) |
| 3 | Pájaros en máquina — `rearDeltFlyMachineSeated` (V9) | 2 x 10–15 | 90 | `rearDeltFlyDumbbellChestSupportedIncline` (V22; banco) |
| 4 | Curl de bíceps con mancuernas — `bicepsCurlDumbbellStandingSupinated` (V4) | 2 x 10–15 | 90 | `bicepsCurlEzBarStanding` (V23) |
 
### LEGS — Piernas (10 series)
Día de piernas de predominio de rodilla, con cadena posterior incluida; no exclusivamente cuádriceps.
| Orden | Ejercicio / código | Objetivo | Descanso | Alternativa |
|---|---|---|---|---|
| 1 | Prensa horizontal — `legPressMachineSelectorizedSeated` (V24) | 2 x 8–12 | 150 | `legPressMachineMidFeet` (V9) |
| 2 | Curl femoral sentado — `legCurlMachineSeated` (V9) | 2 x 10–15 | 90 | `legCurlMachineProne` (V9) |
| 3 | Extensión de cuádriceps — `legExtensionMachineSeated` (V9) | 2 x 10–15 | 90 | — |
| 4 | Puente de glúteos — `gluteBridgeBodyweightFloor` (V33) | 2 x 10–15 | 90 | `hipThrustMachinePlateLoaded` (V24) |
| 5 | Gemelos de pie en máquina — `standingCalfRaiseMachineStanding` (V25) | 2 x 10–15 | 90 | `standingCalfRaiseBodyweight` (V4) |
 
### UPPER — Tren superior (12 series)
| Orden | Ejercicio / código | Objetivo | Descanso |
|---|---|---|---|
| 1 | Press pecho máquina — `chestPressMachinePronatedMediumGrip` (V9) | 2 x 8–12 | 150 |
| 2 | Jalón neutro medio — `latPulldownNeutralMediumGripToChest` (V6) | 2 x 8–12 | 150 |
| 3 | Remo sentado neutro — `seatedCableRowNeutralGrip` (V4) | 2 x 8–12 | 150 |
| 4 | Press hombro máquina — `overheadPressMachineSeated` (V22) | 2 x 8–12 | 120 |
| 5 | Curl bíceps mancuernas — `bicepsCurlDumbbellStandingSupinated` (V4) | 2 x 10–15 | 90 |
| 6 | Tríceps cuerda — `tricepsPushdownCableRope` (V4) | 2 x 10–15 | 90 |
Alternativas de PUSH/PULL por código, sin duplicar dosis.
 
### LOWER — Tren inferior equilibrado (10 series)
Más énfasis en extensión de cadera y estabilidad unilateral que LEGS. Son dos convenciones de plantilla, no categorías anatómicas excluyentes.
| Orden | Ejercicio / código | Objetivo | Descanso | Alternativa |
|---|---|---|---|---|
| 1 | Prensa horizontal — `legPressMachineSelectorizedSeated` (V24) | 2 x 8–12 | 150 | `legPressMachineMidFeet` (V9) |
| 2 | Hip thrust máquina — `hipThrustMachinePlateLoaded` (V24) | 2 x 8–12 | 120 | `gluteBridgeBodyweightFloor` (V33) |
| 3 | Curl femoral sentado — `legCurlMachineSeated` (V9) | 2 x 10–15 | 90 | `legCurlMachineProne` (V9) |
| 4 | Zancada inversa sin carga — `lungeBodyweightReverse` (V24) | 2 x 6–8 por lado | 120 | `airSquatBodyweight` (V33) si falta equilibrio |
| 5 | Gemelos de pie — `standingCalfRaiseMachineStanding` (V25) | 2 x 10–15 | 90 | `standingCalfRaiseBodyweight` (V4) |
Progresión posterior: `romanianDeadliftDumbbellStanding` (V25) tiene requires_caution=true y exige enseñanza de bisagra; no forma parte del nivel inicial ni se añade automáticamente.
 
### FULL_BODY — Cuerpo completo (12 series)
Plantilla inicial recomendada; frecuencia propuesta 2–3 días no consecutivos. Alternar orden o variante solo cuando sea útil.
| Orden | Ejercicio / código | Objetivo | Descanso |
|---|---|---|---|
| 1 | Prensa horizontal — `legPressMachineSelectorizedSeated` (V24) | 2 x 8–12 | 150 |
| 2 | Press pecho máquina — `chestPressMachinePronatedMediumGrip` (V9) | 2 x 8–12 | 150 |
| 3 | Jalón neutro medio — `latPulldownNeutralMediumGripToChest` (V6) | 2 x 8–12 | 120 |
| 4 | Curl femoral sentado — `legCurlMachineSeated` (V9) | 2 x 10–15 | 90 |
| 5 | Remo sentado neutro — `seatedCableRowNeutralGrip` (V4) | 2 x 8–12 | 120 |
| 6 | Puente glúteos suelo — `gluteBridgeBodyweightFloor` (V33) | 2 x 10–15 | 90 |
Opcionales no incluidos en las 12 series: plancha frontal y gemelos si tiempo, objetivo y tolerancia lo justifican; el motor semanal revisará cobertura de hombros, tronco y pantorrillas.
 
### ARMS — Brazos (8 series)
| Orden | Ejercicio / código | Objetivo | Descanso |
|---|---|---|---|
| 1 | Curl barra Z — `bicepsCurlEzBarStanding` (V23) | 2 x 10–12 | 90 |
| 2 | Tríceps cuerda — `tricepsPushdownCableRope` (V4) | 2 x 10–15 | 90 |
| 3 | Curl martillo — `hammerCurlDumbbellStanding` (V9) | 2 x 10–15 | 90 |
| 4 | Tríceps sobre cabeza en polea — `overheadTricepsExtensionCableRope` (V9) | 2 x 10–15 | 90 |
Si la posición sobre cabeza no es cómoda, omitir o sustituir por otra extensión cómoda sin duplicar volumen. Tener en cuenta trabajo indirecto de brazos en PUSH/PULL/UPPER.
 
### CORE — Zona media (8 series)
| Orden | Ejercicio / código | Objetivo | Descanso |
|---|---|---|---|
| 1 | Crunch — `crunchBodyweight` (V4) | 2 x 10–15 | 60 |
| 2 | Dead bug — `deadBugBodyweightAlternating` (V26) | 2 x 6–8 por lado | 60 |
| 3 | Plancha frontal — `plankBodyweightFront` (V9) | 2 x 15–25 s | 60 |
| 4 | Plancha lateral rodillas apoyadas — `sidePlankBodyweightKneeBent` (V26) | 2 x 15–20 s por lado | 60 |
No vender el entrenamiento de core como pérdida localizada de grasa. Isométricos por tiempo, no por repeticiones. La semántica de lados debe quedar explícita.
 
### CONDITIONING — Acondicionamiento sin impacto (8 series)
Dos vueltas a ritmo cómodo, sin cronómetro competitivo: descanso 60–90 s entre ejercicios y 120 s entre vueltas, más si se necesita. El modelo actual puede expresar los ejercicios de forma secuencial (dos series), no representar un circuito real sin ampliación. Si se importa antes de disponer de circuitos, usar series convencionales y explicarlo; no simular orden de circuito duplicando variantes.
| Orden | Ejercicio / código | Objetivo |
|---|---|---|
| 1 | Sentadilla libre — `airSquatBodyweight` (V33) | 8–10 |
| 2 | Flexiones de rodillas — `pushUpKneesBodyweight` (V33) | 5–8 |
| 3 | Puente de glúteos — `gluteBridgeBodyweightFloor` (V33) | 10–12 |
| 4 | Gemelos de pie — `standingCalfRaiseBodyweight` (V4) | 10–15 |
Sin saltos/burpees por defecto. No confundir con una rutina de cardio continuo; reducir dificultad o número de vueltas.
 
### REST — Descanso (0 ejercicios)
Día vacío válido; paseo tranquilo opcional fuera de la prescripción. No asignar series, cargas o calorías obligatorias. Mantener clasificación de descanso al importar.
 
### CARDIO — Cardio continuo (bloqueado para importación automática)
Propuesta: caminata suave 5 min, caminata moderada 10–20 min, vuelta a calma 5 min. Alternativa bicicleta si disponible. V32 define endurance_activities con WALK, BIKE, TREADMILL, RUN, TRAIL_RUN; no se ha localizado variante de ejercicio planificable equivalente en las migraciones examinadas. No usar jumping jacks como sustituto de cardio continuo. Resolver objetivo de actividad por duración sin exigir distancia futura; mantener separación entre plan y actividad registrada.
 
### MOBILITY — Movilidad general (bloqueado para plantilla completa)
Propuesta: deslizamientos en pared `wallSlideBodyweight` (V28; requiere pared según V29), 2 x 8–10; rotación torácica suave, movilidad de cadera 90/90, movilidad de tobillo (1–2 x 6–10 por lado, sin dolor). Estos tres últimos no tienen códigos confirmados en las migraciones revisadas. No reutilizar rotación de hombro con resistencia como si fuese movilidad general. Crear variantes apropiadas con unidades y requisitos correctos tras auditoría; no mostrar esta plantilla como importable aún.
 
### MIXED — Mixto fuerza + cardio (bloqueado para importación completa)
Fuerza: prensa horizontal `legPressMachineSelectorizedSeated` (V24), press pecho máquina `chestPressMachinePronatedMediumGrip` (V9), remo sentado `seatedCableRowNeutralGrip` (V4); 2 x 8–12 cada uno, 120–150 s descanso. Después caminata moderada 10–15 min (WALK en endurance_activities, no ExerciseVariant confirmado). Requiere el mismo soporte de bloques de cardio que CARDIO. No etiquetar una sesión incompleta como mixta.
 
## 4. Hallazgos técnicos y condiciones de aceptación de la siguiente fase
- WorkoutDayType ya define los 13 tipos. Clasificación manual/automática y origen de contenido son independientes. No cambiar clasificación manual ni renombrar enums.
- WorkoutPlanService.addStructure exige variantes activas, orden único y reps enteras, excepto defaultUnit SECONDS que requiere targetDurationSeconds y reps nulo. No almacena rangos ni RIR planificado. No redondear rangos ni guardar esfuerzo objetivo como esfuerzo real. Diseñar rango repsMin/repsMax, duración mínima/máxima (o objetivo puntual explícito), RIR opcional, orden, descanso y alternativas. Mantener compatibilidad con planes antiguos y copiar los campos en duplicación/versionado/importación.
- Los códigos indicados se localizaron en SQL; validar en PostgreSQL con todas las migraciones aplicadas: existencia de variante y ejercicio activos, unidad, requires_caution, equipamiento, instalaciones y lateralidad. Los bancos para mancuernas y el agarre de polea deben comprobarse también a nivel de plantilla. No afirmar que todos los códigos son aptos solo por estar presentes.
- Cardio/movilidad/mixto: no activar importación parcial silenciosa. Diseñar objetivos de actividad planificada independientes de la actividad ejecutada (V32). Catalogar movilidad faltante, no inventar IDs. Acondicionamiento: circuitos y descansos de vuelta explícitos o versión secuencial clara.
- V33 usa metadatos bilaterales para varias variantes; revisar lateralidad/contabilidad de alternancia antes de prescribir repeticiones por lado. No multiplicar series automáticamente por dos sin definir contrato.
- Versionar plantillas, conservar fuente, nivel, fecha de revisión, requisitos y motivo de selección. Generar copia editable en el plan; cambios futuros en plantilla no alteran planes guardados.
- Validar que la planificación semanal tenga dosis y recuperación razonables, incluya los principales grupos musculares y no sume alternativas. La selección de días no constituye por sí misma asesoramiento personalizado.
- Pruebas futuras: enumeración de las 13 categorías, REST vacío, IDs activos, unidad compatible, series y orden, sustituciones, equipos, guardado/copia/versionado, clasificación manual/automática, importación de sesión, ausencia de peso real/RIR real precargado y bloqueos visibles de categorías incompletas.
- Revisión profesional de ejercicio/seguridad previa a publicación. Los criterios exactos son propuestas de producto.
 
## 5. Referencias de base
- ACSM, 2026: Resistance Training Prescription for Muscle Function, Hypertrophy, and Physical Performance in Healthy Adults. https://doi.org/10.1249/MSS.0000000000003897
- AHA, 2023: Resistance Exercise Training in Individuals With and Without Cardiovascular Disease. https://pmc.ncbi.nlm.nih.gov/articles/PMC11209834/
- Selecting Resistance Training Exercises for Novices: A Delphi Study with Expert Consensus. https://pmc.ncbi.nlm.nih.gov/articles/PMC11873903/
- Better Health Channel: Resistance training – health benefits. https://www.betterhealth.vic.gov.au/health/healthyliving/resistance%20training-health-benefits
 
## 6. Próximo paso
Diseñar y probar el modelo de plantillas y prescripciones sin modificar el editor todavía. Resolver rangos y semántica unilateral; validar códigos sobre BD real. Preparar soporte explícito de cardio/movilidad/circuitos antes de activar todas las plantillas. No implementar IA ni personalización avanzada en esta fase.
