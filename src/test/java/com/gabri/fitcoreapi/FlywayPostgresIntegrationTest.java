package com.gabri.fitcoreapi;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class FlywayPostgresIntegrationTest {
    private static final String TEST_JWT_SECRET =
            "ZmFrZVN1cGVyU2VjdXJlQmFzZTY0S2V5Rm9yRml0Q29yZUFwaVByb2plY3QxMjM0NTY3ODkw";

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("app.fitcore.weekly.internal-preview-enabled", () -> "true");
        registry.add("app.fitcore.weekly.internal-import-enabled", () -> "true");
        registry.add("app.security.jwt.secret", () -> TEST_JWT_SECRET);
    }

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void appliesAllMigrationsAndValidatesTheSchema() {
        Integer version = jdbcTemplate.queryForObject(
                "select max(cast(version as integer)) from flyway_schema_history where success = true",
                Integer.class);
        assertEquals(57, version);
    }

    @Autowired
    com.gabri.fitcoreapi.workout.repository.WorkoutDayTemplateRepository templateRepository;

    @Autowired
    com.gabri.fitcoreapi.exercise.repository.ExerciseVariantRepository variantRepository;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsVersionedTemplateWithIndependentOptions() {
        var template = new com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate(
                "test-push", 1, "Test push",
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.PUSH,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER,
                null, "integration test");
        var prescription = new com.gabri.fitcoreapi.workout.domain.TrainingPrescription(
                2, com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.REPETITIONS,
                8, 12, com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.TOTAL,
                3, 4, 150);
        template.addOption(1, 1, variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow(), prescription, null, null);
        template.addOption(1, 2, variantRepository.findByCodeAndActiveTrue("chestPressMachineNeutralMediumGrip").orElseThrow(), prescription, null, null);
        templateRepository.saveAndFlush(template);
        var found = templateRepository.findByCodeAndVersion("test-push", 1).orElseThrow();
        assertEquals(2, found.getExercises().size());
        assertEquals(1, found.getPrimaryExercises().size());
        assertEquals(12, found.getPrimaryExercises().getFirst().getPrescription().getTargetMax());
        assertEquals(2, jdbcTemplate.queryForObject("select count(*) from workout_template_exercises where template_id = ?", Integer.class, found.getId()));
    }

    @jakarta.persistence.PersistenceContext
    jakarta.persistence.EntityManager templateEntityManager;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsAndReloadsMixedTemplateWithoutCreatingExecutedActivities() {
        var template = new com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate(
                "test-mixed-v39", 1, "Mixed test",
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MIXED,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER,
                null, "integration test");
        var warmUp = new com.gabri.fitcoreapi.workout.domain.CardioPrescription(
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.WALK,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.WARM_UP,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.EASY, 300, 300, null);
        var main = new com.gabri.fitcoreapi.workout.domain.CardioPrescription(
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.STATIONARY_BIKE,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.MAIN,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.MODERATE, 600, 900, null);
        var prescription = new com.gabri.fitcoreapi.workout.domain.TrainingPrescription(
                2, com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.REPETITIONS, 8, 12,
                com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.TOTAL, 3, 4, 150);
        int activitiesBefore = jdbcTemplate.queryForObject("select count(*) from endurance_activities", Integer.class);
        template.addCardioBlock(1, warmUp, "Easy");
        template.addOption(2, 1, variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow(), prescription, null, null);
        template.addCardioBlock(3, main, "Moderate");
        templateRepository.saveAndFlush(template);
        templateEntityManager.clear();
        var found = templateRepository.findByCodeAndVersion("test-mixed-v39", 1).orElseThrow();
        assertEquals(java.util.List.of(1,2,3), found.getOrderedSteps().stream()
                .map(com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.OrderedStep::order).toList());
        assertEquals(1, found.getPrimaryExercises().size());
        assertEquals(900, found.getCardioBlocks().get(1).getPrescription().getDurationMaxSeconds());
        org.junit.jupiter.api.Assertions.assertNull(found.getCardioBlocks().get(1).getPrescription().getTargetDistanceMeters());
        assertEquals(2, jdbcTemplate.queryForObject("select count(*) from workout_template_cardio_blocks where template_id = ?", Integer.class, found.getId()));
        assertEquals(activitiesBefore, jdbcTemplate.queryForObject("select count(*) from endurance_activities", Integer.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsAndReloadsCircuitWithSingleStationDefinitions() {
        var template = new com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate(
                "test-circuit-v40", 1, "Circuit test",
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.CONDITIONING,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER,
                null, "integration test");
        var station = new com.gabri.fitcoreapi.workout.domain.TrainingPrescription(
                1, com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.REPETITIONS, 8, 10,
                com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.TOTAL, 3, 4, 0);
        var codes = java.util.List.of("airSquatBodyweight", "pushUpKneesBodyweight",
                "gluteBridgeBodyweightFloor", "standingCalfRaiseBodyweight");
        for (int i=0; i<codes.size(); i++)
            template.addOption(i+1, 1, variantRepository.findByCodeAndActiveTrue(codes.get(i)).orElseThrow(), station, null, null);
        template.addCircuit("Basic circuit", 1, 4, 2, 60, 120, "Comfortable pace");
        templateRepository.saveAndFlush(template);
        templateEntityManager.clear();
        var found = templateRepository.findByCodeAndVersion("test-circuit-v40", 1).orElseThrow();
        assertEquals(4, found.getPrimaryExercises().size());
        assertEquals(1, found.getExecutionBlocks().size());
        assertEquals(8L, found.getPlannedPrimarySets());
        assertEquals(480L, found.getCircuits().getFirst().getPlannedRestSeconds());
        assertEquals(codes, found.getExecutionBlocks().getFirst().steps().stream()
                .map(s -> s.options().getFirst().getVariant().getCode()).toList());
        assertEquals(4, jdbcTemplate.queryForObject("select count(*) from workout_template_exercises where template_id = ?", Integer.class, found.getId()));
        assertEquals(1, jdbcTemplate.queryForObject("select count(*) from workout_template_circuits where template_id = ?", Integer.class, found.getId()));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> found.addCircuit("Stored", 1, 2, 2, 60, 120, null));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsSavedPlanRangesAndFixedLegacyTargets() {
        var user = new com.gabri.fitcoreapi.user.domain.User("Plan range test","v41-plan-range@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var plan = new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),
                "Range test",null,1,true,java.time.LocalDate.of(2026,12,1),null);
        plan.setUser(user);
        var day = new com.gabri.fitcoreapi.workout.domain.WorkoutDay("Push",1,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.PUSH);
        var variant = variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow();
        var ranged = new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,2,8,150,1);
        ranged.configureTargetExtensions(12,null,3,4);
        day.addWorkoutExercise(ranged);
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,2,10,90,2));
        plan.addWorkoutDay(day);
        templateEntityManager.persist(plan);
        templateEntityManager.flush();
        var id = plan.getId();
        templateEntityManager.clear();
        var loaded = templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutPlan.class,id);
        var rows = loaded.getWorkoutDays().getFirst().getWorkoutExercises().stream()
                .sorted(java.util.Comparator.comparing(com.gabri.fitcoreapi.workout.domain.WorkoutExercise::getExerciseOrder)).toList();
        assertEquals(12,rows.getFirst().getRepsMax());
        assertEquals(4,rows.getFirst().getTargetRirMax());
        assertEquals(10,rows.getLast().getReps());
        org.junit.jupiter.api.Assertions.assertNull(rows.getLast().getRepsMax());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void savesPairedSideTargetsAndKeepsLegacyMode() {
        var user = new com.gabri.fitcoreapi.user.domain.User("Side test","v42-side@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var plan = new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),
                "Side test",null,1,true,java.time.LocalDate.of(2026,12,1),null);
        plan.setUser(user);
        var day = new com.gabri.fitcoreapi.workout.domain.WorkoutDay("Core",1,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.CORE);
        var variant = variantRepository.findByCodeAndActiveTrue("sidePlankBodyweightKneeBent").orElseThrow();
        var paired = new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,2,null,60,1,20,null);
        paired.configureTargetExtensions(null,30,null,null);
        paired.configureCountingMode(com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.PER_SIDE);
        day.addWorkoutExercise(paired);
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,2,null,60,2,20,null));
        plan.addWorkoutDay(day);
        templateEntityManager.persist(plan);
        templateEntityManager.flush();
        var id = plan.getId();
        templateEntityManager.clear();
        var loaded = templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutPlan.class,id);
        var rows=loaded.getWorkoutDays().getFirst().getWorkoutExercises().stream()
                .sorted(java.util.Comparator.comparing(com.gabri.fitcoreapi.workout.domain.WorkoutExercise::getExerciseOrder)).toList();
        assertEquals("PER_SIDE",rows.getFirst().getCountingMode().name());
        assertEquals("TOTAL",rows.getLast().getCountingMode().name());
        var sessionExercise=new com.gabri.fitcoreapi.workout.domain.WorkoutSessionExercise(rows.getFirst(),rows.getFirst().getExerciseVariant(),60,false,0,0,null,null,null,null);
        assertEquals("PER_SIDE",sessionExercise.getCountingMode().name());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsMixedCardioPlanAndAllDayCategories() {
        var user = new com.gabri.fitcoreapi.user.domain.User("Cardio test","v43-cardio@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var plan = new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),
                "Mixed test",null,1,true,java.time.LocalDate.of(2026,12,1),null);
        plan.setUser(user);
        int order=1;
        for (var type : com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values()) {
            var day = new com.gabri.fitcoreapi.workout.domain.WorkoutDay(type.name(),order++,type);
            if(type == com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MIXED) {
                var variant = variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow();
                day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,2,10,90,2));
                var request = new com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayCardioBlockRequest(1,
                        com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.WALK,
                        com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.WARM_UP,
                        com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.EASY,300,300,null,"Easy");
                day.addCardioBlock(request.toDomain());
                var main = new com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayCardioBlockRequest(3,
                        com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.STATIONARY_BIKE,
                        com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.MAIN,
                        com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.MODERATE,600,900,null,"Talk test");
                day.addCardioBlock(main.toDomain());
            }
            plan.addWorkoutDay(day);
        }
        int activitiesBefore = jdbcTemplate.queryForObject("select count(*) from endurance_activities", Integer.class);
        templateEntityManager.persist(plan);
        templateEntityManager.flush();
        var id = plan.getId();
        templateEntityManager.clear();
        var loaded=templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutPlan.class,id);
        assertEquals(13,loaded.getWorkoutDays().size());
        var mixed=loaded.getWorkoutDays().stream().filter(day -> day.getDayType()==com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MIXED).findFirst().orElseThrow();
        assertEquals(java.util.List.of(1,3),mixed.getCardioBlocks().stream().map(b->b.getBlockOrder()).toList());
        assertEquals(2,mixed.getWorkoutExercises().getFirst().getExerciseOrder());
        var dto=com.gabri.fitcoreapi.workout.dto.WorkoutDayResponse.from(mixed);
        assertEquals(900,dto.cardioBlocks().getLast().durationMaxSeconds());
        org.junit.jupiter.api.Assertions.assertNull(dto.cardioBlocks().getLast().targetDistanceMeters());
        assertEquals(activitiesBefore,jdbcTemplate.queryForObject("select count(*) from endurance_activities", Integer.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsSessionCardioSnapshotsAndOptionalResultsWithoutEnduranceWrites() {
        var user = new com.gabri.fitcoreapi.user.domain.User("Session cardio test","v44-cardio@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var session = new com.gabri.fitcoreapi.workout.domain.WorkoutSession(
                java.time.LocalDate.of(2026,12,6),
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,30,null,null);
        session.setUser(user);
        var prescription = new com.gabri.fitcoreapi.workout.domain.CardioPrescription(
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.STATIONARY_BIKE,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.MAIN,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.MODERATE,600,900,
                new java.math.BigDecimal("4000.00"));
        var completed = session.addCardioBlock(new com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock(3,prescription,"Main"));
        session.addCardioBlock(new com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock(1,prescription,"Pending"));
        completed.recordResult(null,750,null,null,null,null,null);
        int activitiesBefore = jdbcTemplate.queryForObject("select count(*) from endurance_activities", Integer.class);
        templateEntityManager.persist(session);
        templateEntityManager.flush();
        var id = session.getId();
        templateEntityManager.clear();
        var loaded = templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutSession.class,id);
        assertEquals(java.util.List.of(1,3),loaded.getCardioBlocks().stream().map(b -> b.getBlockOrder()).toList());
        var first = loaded.getCardioBlocks().getFirst();
        var last = loaded.getCardioBlocks().getLast();
        assertEquals("PENDING",first.getStatus().name());
        org.junit.jupiter.api.Assertions.assertNull(first.getActualElapsedSeconds());
        assertEquals("COMPLETED",last.getStatus().name());
        assertEquals(750,last.getActualElapsedSeconds());
        assertEquals(900,last.getPrescription().getDurationMaxSeconds());
        assertEquals(new java.math.BigDecimal("4000.00"),last.getPrescription().getTargetDistanceMeters());
        org.junit.jupiter.api.Assertions.assertNull(last.getActualDistanceMeters());
        org.junit.jupiter.api.Assertions.assertNull(last.getActualMovingSeconds());
        assertEquals(activitiesBefore,jdbcTemplate.queryForObject("select count(*) from endurance_activities", Integer.class));
    }

    @Autowired
    com.gabri.fitcoreapi.endurance.service.EnduranceActivityService enduranceHistory;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void mergesCompletedSessionCardioAndManualActivitiesWithoutCopyingOrLeaking() {
        var user = new com.gabri.fitcoreapi.user.domain.User("History test","v46-history@test.invalid",25,null,null);
        var other = new com.gabri.fitcoreapi.user.domain.User("Other history","v46-other@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        templateEntityManager.persist(other);
        var date=java.time.LocalDate.of(2026,12,6);
        var p=new com.gabri.fitcoreapi.workout.domain.CardioPrescription(
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.STATIONARY_BIKE,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.MAIN,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.MODERATE,600,900,null);
        var completed = new com.gabri.fitcoreapi.workout.domain.WorkoutSession(date,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,30,null,null);
        completed.setUser(user);
        var result=completed.addCardioBlock(new com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock(1,p,null));
        result.recordResult(null,750,null,null,null,null,null);
        completed.addCardioBlock(new com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock(2,p,null)).skip();
        completed.complete(java.time.Instant.now());
        templateEntityManager.persist(completed);
        var ongoing = new com.gabri.fitcoreapi.workout.domain.WorkoutSession(date,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,30,null,null);
        ongoing.setUser(user);
        ongoing.addCardioBlock(new com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock(1,p,null))
                .recordResult(null,300,null,null,null,null,null);
        templateEntityManager.persist(ongoing);
        var manual=new com.gabri.fitcoreapi.endurance.dto.CreateEnduranceActivityRequest("RUN",
                java.time.Instant.parse("2026-12-05T12:00:00Z"),1800,null,null,null,null,null,null,null,java.util.List.of());
        enduranceHistory.createManual(user.getId(),manual);
        enduranceHistory.createManual(other.getId(),manual);
        templateEntityManager.flush();
        var userId=user.getId();
        int before=jdbcTemplate.queryForObject("select count(*) from endurance_activities",Integer.class);
        templateEntityManager.clear();
        var rows=enduranceHistory.history(userId);
        assertEquals(2,rows.size());
        var session=rows.stream().filter(a->a.source().equals("WORKOUT_SESSION")).findFirst().orElseThrow();
        assertEquals(date,session.sessionDate());
        assertEquals("STATIONARY_BIKE",session.modality());
        assertEquals(750,session.elapsedSeconds());
        org.junit.jupiter.api.Assertions.assertNull(session.startedAt());
        org.junit.jupiter.api.Assertions.assertNull(session.distanceMeters());
        org.junit.jupiter.api.Assertions.assertNull(session.averageSpeedKmh());
        assertEquals(2,enduranceHistory.history(userId).size());
        assertEquals(before,jdbcTemplate.queryForObject("select count(*) from endurance_activities",Integer.class));
        assertEquals(1,enduranceHistory.list(userId).size());
        org.junit.jupiter.api.Assertions.assertNull(enduranceHistory.list(userId).getFirst().getMovingSeconds());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsSavedCircuitWithMixedActivitiesAndNoExecutionRows() {
        var user = new com.gabri.fitcoreapi.user.domain.User("Circuit test","v47-circuit@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var plan=new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),
                "Circuit plan",null,1,true,java.time.LocalDate.of(2026,12,6),null);
        plan.setUser(user);
        var day=new com.gabri.fitcoreapi.workout.domain.WorkoutDay("Mixed circuit",1,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MIXED);
        var variant=variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow();
        var cardio=new com.gabri.fitcoreapi.workout.domain.CardioPrescription(
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Modality.WALK,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Phase.WARM_UP,
                com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.EASY,300,300,null);
        day.addCardioBlock(new com.gabri.fitcoreapi.workout.domain.WorkoutDayCardioBlock(1,cardio,null));
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,1,10,0,2));
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,1,12,0,3));
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,3,8,90,4));
        day.addCircuit("Circuit A",2,3,3,30,90,"Comfortable pace");
        plan.addWorkoutDay(day);
        int sessions=jdbcTemplate.queryForObject("select count(*) from workout_sessions",Integer.class);
        templateEntityManager.persist(plan);
        templateEntityManager.flush();
        var id=day.getId();
        templateEntityManager.clear();
        var loaded=templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutDay.class,id);
        assertEquals(1,loaded.getCircuits().size());
        assertEquals("Circuit A",loaded.getCircuits().getFirst().getName());
        assertEquals(3,loaded.getCircuits().getFirst().getRounds());
        assertEquals(270L,loaded.getCircuits().getFirst().getPlannedRestSeconds());
        assertEquals(9L,loaded.getPlannedExerciseSets());
        assertEquals(java.util.List.of(1,2,4),loaded.getExecutionBlocks().stream().map(b->b.order()).toList());
        assertEquals(3,loaded.getWorkoutExercises().size());
        assertEquals(sessions,jdbcTemplate.queryForObject("select count(*) from workout_sessions",Integer.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsCircuitExecutionWithExistingRoundLogsAndRestoresProgress() {
        var user = new com.gabri.fitcoreapi.user.domain.User("Circuit execution","v48-circuit@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var plan=new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),
                "Circuit plan",null,1,true,java.time.LocalDate.of(2026,12,6),null);
        plan.setUser(user);
        var day=new com.gabri.fitcoreapi.workout.domain.WorkoutDay("Circuit",1,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MIXED);
        var variant=variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow();
        var first=new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,1,8,0,1);
        first.configureTargetExtensions(12,null,2,3);
        day.addWorkoutExercise(first);
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,1,10,0,2));
        day.addCircuit("A",1,2,3,30,90,"Control");
        plan.addWorkoutDay(day);
        templateEntityManager.persist(plan);
        templateEntityManager.flush();
        var session=new com.gabri.fitcoreapi.workout.domain.WorkoutSession(java.time.LocalDate.of(2026,12,6),
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,30,null,null);
        session.setUser(user);
        session.setWorkoutDay(day);
        var circuit=session.addCircuit(day.getCircuits().getFirst());
        var firstLog=circuit.sequence().getFirst().log();
        firstLog.update(1,new java.math.BigDecimal("20.00"),10,2,null,true,null);
        firstLog.getWorkoutSessionExercise().synchronizeSetSummary();
        templateEntityManager.persist(session);
        templateEntityManager.flush();
        var id=session.getId();
        var circuitId=circuit.getId();
        templateEntityManager.clear();
        var loaded=templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutSession.class,id);
        var restored=loaded.getCircuits().getFirst();
        assertEquals(circuitId,restored.getId());
        assertEquals("A",restored.getName());
        assertEquals(6L,restored.progress().total());
        assertEquals(1L,restored.progress().performed());
        assertEquals(1,restored.progress().next().round());
        assertEquals(2,restored.progress().next().station());
        assertEquals(90,restored.progress().next().restAfterSeconds());
        assertEquals(12,restored.getStations().getFirst().getPlannedRepsMax());
        assertEquals(3,restored.getStations().getFirst().getPlannedSets());
        assertEquals(2,loaded.getSessionExercises().size());
        assertEquals(6,jdbcTemplate.queryForObject("""
                select count(*) from exercise_set_logs l
                join workout_session_exercises e on e.id=l.workout_session_exercise_id
                where e.workout_session_id=?
                """,Integer.class,id));
        org.junit.jupiter.api.Assertions.assertNull(restored.progress().next().log().getReps());
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,()->loaded.complete(java.time.Instant.now()));
        var skipped=restored.progress().next().log();
        skipped.skipCircuitStation(java.time.Instant.now());
        skipped.getWorkoutSessionExercise().synchronizeSetSummary();
        templateEntityManager.flush();
        templateEntityManager.clear();
        var after=templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutSession.class,id).getCircuits().getFirst();
        assertEquals(1L,after.progress().performed());
        assertEquals(1L,after.progress().skipped());
        assertEquals(2,after.progress().next().round());
        assertEquals(1,after.progress().next().station());
        assertEquals(0,after.getStations().getLast().getPerformedSets());
        org.junit.jupiter.api.Assertions.assertNotNull(after.sequence().get(1).log().getCircuitResolvedAt());
        org.junit.jupiter.api.Assertions.assertNull(after.sequence().get(1).log().getReps());
        assertEquals(6,jdbcTemplate.queryForObject("""
                select count(*) from exercise_set_logs l
                join workout_session_exercises e on e.id=l.workout_session_exercise_id
                where e.workout_session_id=?
                """,Integer.class,id));
    }

    @Autowired
    com.gabri.fitcoreapi.progress.service.TrainingStatisticsService trainingStatistics;
    @Autowired
    com.gabri.fitcoreapi.progress.service.ExerciseProgressService exerciseProgress;
    @Autowired
    com.gabri.fitcoreapi.workout.repository.WorkoutSessionExerciseRepository sessionExerciseHistory;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void countsCircuitWorkExactlyOnceAndIgnoresOmittedAndUnfinishedSessions() {
        var user=new com.gabri.fitcoreapi.user.domain.User("Circuit statistics","circuit-stats@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var date=java.time.LocalDate.of(2026,12,6);
        var plan=new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),"Circuit statistics",null,1,true,date,null);
        plan.setUser(user);
        var day=new com.gabri.fitcoreapi.workout.domain.WorkoutDay("Circuit",1,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MIXED);
        var variant=variantRepository.findByCodeAndActiveTrue("chestPressMachinePronatedMediumGrip").orElseThrow();
        var plank=variantRepository.findByCodeAndActiveTrue("sidePlankBodyweightKneeBent").orElseThrow();
        day.addWorkoutExercise(new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(variant,1,10,0,1));
        var timed=new com.gabri.fitcoreapi.workout.domain.WorkoutExercise(plank,1,null,0,2,20,null);
        timed.configureCountingMode(com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.PER_SIDE);
        day.addWorkoutExercise(timed);
        day.addCircuit("A",1,2,3,30,90,null);
        plan.addWorkoutDay(day);templateEntityManager.persist(plan);templateEntityManager.flush();
        var session=new com.gabri.fitcoreapi.workout.domain.WorkoutSession(date,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,30,null,null);
        session.setUser(user);session.setWorkoutDay(day);
        var c=session.addCircuit(day.getCircuits().getFirst());
        var first=c.sequence().get(0).log();
        first.update(1,new java.math.BigDecimal("20.00"),10,2,null,true,null);
        first.markCircuitResult(java.time.Instant.now());
        var second=c.sequence().get(1).log();
        second.update(1,null,null,null,null,true,null);
        second.updateMetrics(25,null,null,null,"BODYWEIGHT");
        second.markCircuitResult(java.time.Instant.now());
        assertEquals(50L,second.totalWorkSeconds());
        assertEquals(0,second.estimatedOneRepMax().signum());
        c.sequence().stream().filter(step->!step.log().isCircuitResolved()).forEach(step->step.log().skipCircuitStation(java.time.Instant.now()));
        c.getStations().forEach(com.gabri.fitcoreapi.workout.domain.WorkoutSessionExercise::synchronizeSetSummary);
        templateEntityManager.persist(session);templateEntityManager.flush();
        var userId=user.getId();
        assertEquals(0L,trainingStatistics.getStatistics(userId,date,date).current().completedSets());
        session.complete(java.time.Instant.now());templateEntityManager.flush();
        // A later completed, fully omitted circuit must not hide the earlier actual performance.
        var skippedSession=new com.gabri.fitcoreapi.workout.domain.WorkoutSession(date.plusDays(1),
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,1,null,null);
        skippedSession.setUser(user);skippedSession.setWorkoutDay(day);
        var skipped=skippedSession.addCircuit(day.getCircuits().getFirst());
        skipped.sequence().forEach(step->step.log().skipCircuitStation(java.time.Instant.now()));
        skipped.getStations().forEach(com.gabri.fitcoreapi.workout.domain.WorkoutSessionExercise::synchronizeSetSummary);
        skippedSession.complete(java.time.Instant.now());templateEntityManager.persist(skippedSession);
        templateEntityManager.flush();
        var sessionId=session.getId();
        var skippedId=skippedSession.getId();
        var variantId=variant.getId();
        templateEntityManager.clear();
        var stats=trainingStatistics.getStatistics(userId,date,date.plusDays(1)).current();
        assertEquals(2L,stats.workouts());
        assertEquals(2L,stats.completedSets());
        assertEquals(new java.math.BigDecimal("200.00"),stats.totalVolume());
        assertEquals(new java.math.BigDecimal("26.67"),stats.bestEstimatedOneRepMax());
        assertEquals(2L,stats.circuits().circuits());
        assertEquals(12L,stats.circuits().plannedStations());
        assertEquals(2L,stats.circuits().performedStations());
        assertEquals(10L,stats.circuits().skippedStations());
        assertEquals(0L,stats.circuits().pendingStations());
        assertEquals(0L,stats.circuits().fullyPerformedCircuits());
        assertEquals(new java.math.BigDecimal("16.67"),stats.circuits().performedPercent());
        var history=exerciseProgress.byVariant(userId,"chestPressMachinePronatedMediumGrip");
        assertEquals(1L,history.completedSets());
        assertEquals(new java.math.BigDecimal("200.00"),history.totalVolume());
        var timedHistory=exerciseProgress.byVariant(userId,"sidePlankBodyweightKneeBent");
        assertEquals(1L,timedHistory.timedSets());
        assertEquals(25,timedHistory.maximumDurationSeconds());
        assertEquals(0,timedHistory.totalVolume().signum());
        assertEquals(com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.PER_SIDE,timedHistory.history().getFirst().countingMode());
        var previous=sessionExerciseHistory.findFirstByWorkoutSessionUserIdAndExerciseVariantIdAndCountingModeAndWorkoutSessionStatusAndWorkoutSessionIdNotAndWorkoutSessionSessionDateLessThanEqualAndSetLogsCompletedTrueOrderByWorkoutSessionSessionDateDescWorkoutSessionCompletedAtDescIdDesc(
                userId,variantId,com.gabri.fitcoreapi.workout.domain.TrainingPrescription.CountingMode.TOTAL,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionStatus.COMPLETED,-1L,date.plusDays(2)).orElseThrow();
        assertEquals(sessionId,previous.getWorkoutSession().getId());
        org.junit.jupiter.api.Assertions.assertNotEquals(skippedId,previous.getWorkoutSession().getId());
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.TemplateEquipmentResolver equipmentResolver;

    @Autowired
    com.gabri.fitcoreapi.workout.service.TemplateValidationService templateValidator;

    @Autowired
    com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService templateGenerator;

    @Autowired
    com.gabri.fitcoreapi.workout.service.TemplateCatalogService templateCatalog;
    @Autowired
    org.springframework.test.web.servlet.MockMvc templateMvc;
    @Autowired
    com.gabri.fitcoreapi.auth.service.JwtService templateJwt;

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    void listsOnlyCurrentLibraryAndReturnsOrderedNeutralDetailsAndExplicitInventoryPreview(){
        var summaries=templateCatalog.list(null,null,null);
        assertEquals(13,summaries.size());
        assertEquals("fitcore-beginner-full-body",summaries.getFirst().code());
        assertEquals(50,summaries.stream().mapToInt(s->s.exerciseCount()).sum());
        assertEquals(51,summaries.stream().mapToInt(s->s.alternativeCount()).sum());
        org.junit.jupiter.api.Assertions.assertTrue(summaries.stream().allMatch(s->s.version()==2&&s.reviewStatus().equals("PENDING_PROFESSIONAL_REVIEW")));
        assertEquals(1,templateCatalog.list(com.gabri.fitcoreapi.workout.domain.WorkoutDayType.CARDIO,null,null).size());
        assertEquals(0,templateCatalog.list(null,com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.ADVANCED,null).size());
        assertEquals("fitcore-beginner-pull",templateCatalog.list(null,null,"TIRÓN").getFirst().code());
        var mixed=templateCatalog.detail("fitcore-beginner-mixed",2);
        assertEquals(6,mixed.steps().size());
        assertEquals(java.util.List.of(1,2,3,4,5,6),mixed.steps().stream().map(s->s.order()).toList());
        assertEquals(1200L,mixed.template().cardioMinSeconds());
        assertEquals(1500L,mixed.template().cardioMaxSeconds());
        assertEquals("WALK",mixed.steps().getFirst().cardio().modality());
        org.junit.jupiter.api.Assertions.assertTrue(mixed.steps().get(1).options().getFirst().required().contains(com.gabri.fitcoreapi.workout.domain.TemplateCapability.SELECTORIZED_LEG_PRESS));
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var preview=templateCatalog.preview("fitcore-beginner-full-body",2,home);
        org.junit.jupiter.api.Assertions.assertTrue(preview.definitionValid());
        org.junit.jupiter.api.Assertions.assertFalse(preview.readyForGeneration());
        assertEquals(java.util.List.of(3,4,5),preview.resolution().blockedOrders());
        assertEquals("pushUpKneesBodyweight",preview.resolution().steps().get(1).selected().variantCode());
        assertEquals(5,preview.resolution().steps().get(1).selected().dose().min());
        var conditioning=templateCatalog.preview("fitcore-beginner-conditioning",2,home);
        org.junit.jupiter.api.Assertions.assertTrue(conditioning.readyForGeneration());
        assertEquals(8L,conditioning.template().plannedExerciseSets());
        assertEquals(2,conditioning.resolution().circuits().getFirst().rounds());
        org.junit.jupiter.api.Assertions.assertTrue(templateCatalog.preview("fitcore-beginner-rest",2,java.util.Set.of()).readyForGeneration());
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.ResourceNotFoundException.class,
                ()->templateCatalog.detail("fitcore-beginner-full-body",1));
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.ResourceNotFoundException.class,
                ()->templateCatalog.detail("test-push",1));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void templateRoutesRequireOwnAccountAndNeverWritePlans() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Template viewer","viewer-template@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other viewer","viewer-other@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);
        templateEntityManager.persist(new com.gabri.fitcoreapi.auth.domain.UserCredential(user,"test-hash",
                com.gabri.fitcoreapi.auth.domain.UserRole.USER));
        templateEntityManager.flush();
        var token=templateJwt.generateToken(org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password("test-hash").roles("USER").build());
        var bearer="Bearer "+token;
        var base="/api/users/"+user.getId()+"/workout-templates";
        var before=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/users/"+other.getId()+"/workout-templates")
                .header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base).header("Authorization",bearer)
                .param("dayType","CONDITIONING"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].plannedExerciseSets").value(8));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base+"/fitcore-beginner-conditioning/versions/2")
                .header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.steps[0].options[0].required[0]").value("STANDING_SPACE"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.steps[0].options[0].status").doesNotExist());
        String preview=base+"/fitcore-beginner-conditioning/versions/2/preview";
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(preview)
                .header("Authorization",bearer).contentType("application/json").content("{\"inventory\":[\"FLOOR_SPACE\",\"STANDING_SPACE\"]}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForGeneration").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.resolution.circuits[0].rounds").value(2));
        for(String body:java.util.List.of("{}","{\"inventory\":null}","{\"inventory\":[\"UNKNOWN\"]}","{\"inventory\":[\"FLOOR_SPACE\",\"FLOOR_SPACE\"]}","{invalid")){
            templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(preview)
                    .header("Authorization",bearer).contentType("application/json").content(body))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        }
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(preview)
                .header("Authorization",bearer).contentType("application/json").content("{\"inventory\":[]}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForGeneration").value(false));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base+"/fitcore-beginner-conditioning/versions/1")
                .header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
        var pushPreview=base+"/fitcore-beginner-push/versions/2/preview";
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(pushPreview)
                .header("Authorization",bearer).contentType("application/json")
                .content("""
                    {"inventory":["CHEST_PRESS_MACHINE","FLOOR_SPACE"],"preferences":[{"stepOrder":1,"optionOrder":3}]}
                    """))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.resolution.steps[0].selected.variantCode").value("pushUpKneesBodyweight"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.resolution.steps[0].selected.dose.min").value(5));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(pushPreview)
                .header("Authorization",bearer).contentType("application/json")
                .content("""
                    {"inventory":["CHEST_PRESS_MACHINE"],"preferences":[{"stepOrder":1,"optionOrder":3}]}
                    """))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.resolution.steps[0].selected").doesNotExist())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForGeneration").value(false));
        for(String body:java.util.List.of(
                "{\"inventory\":[],\"preferences\":[{\"stepOrder\":1,\"optionOrder\":99}]}",
                "{\"inventory\":[],\"preferences\":[{\"stepOrder\":1,\"optionOrder\":1},{\"stepOrder\":1,\"optionOrder\":2}]}",
                "{\"inventory\":[],\"preferences\":[{\"stepOrder\":0,\"optionOrder\":1}]}",
                "{\"inventory\":[],\"preferences\":[{\"stepOrder\":9,\"optionOrder\":1}]}")){
            templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(pushPreview)
                    .header("Authorization",bearer).contentType("application/json").content(body))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        }
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(base+"/fitcore-beginner-cardio/versions/2/preview")
                .header("Authorization",bearer).contentType("application/json")
                .content("""
                    {"inventory":["SAFE_WALKING_SURFACE"],"preferences":[{"stepOrder":1,"optionOrder":1}]}
                    """))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        assertEquals(before,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.WorkoutPlanService generatedPlanService;

    private com.fasterxml.jackson.databind.node.ObjectNode confirmedTemplateDraft(
            com.fasterxml.jackson.databind.ObjectMapper mapper,String code,int order,
            java.util.Set<com.gabri.fitcoreapi.workout.domain.TemplateCapability> inventory) {
        var preview=templateCatalog.preview(code,2,inventory);
        org.junit.jupiter.api.Assertions.assertTrue(preview.readyForGeneration());
        var choices=new java.util.HashMap<Integer,Integer>();
        preview.resolution().steps().forEach(step->{if(step.selected()!=null)choices.put(step.order(),step.selected().optionOrder());});
        var selection=new com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService.Selection(code,2,inventory,choices);
        var day=templateGenerator.materializeDay(selection,order).day();
        var node=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.valueToTree(
                com.gabri.fitcoreapi.workout.dto.WorkoutDayResponse.from(day));
        node.put("preservesTemplateMetadata",true);
        var source=node.putObject("templateImport");
        source.put("code",code);source.put("version",2);source.put("customized",false);
        var caps=source.putArray("inventory");inventory.stream().sorted().forEach(c->caps.add(c.name()));
        var prefs=source.putArray("preferences");choices.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .forEach(e->{var row=prefs.addObject();row.put("stepOrder",e.getKey());row.put("optionOrder",e.getValue());});
        return node;
    }

    private com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest importRequest(
            com.fasterxml.jackson.databind.ObjectMapper mapper,com.fasterxml.jackson.databind.JsonNode node){
        return mapper.convertValue(node,com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void savesEveryConfirmedTemplateThroughOrdinaryPlanEditorAndRevisesIndependentDays() {
        var user=new com.gabri.fitcoreapi.user.domain.User("Template editor","template-editor@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.flush();
        var userId=user.getId();
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,false);
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var requests=new java.util.ArrayList<com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest>();
        int order=1;
        for(var type:com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values()){
            String code="fitcore-beginner-"+type.name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
            requests.add(importRequest(mapper,confirmedTemplateDraft(mapper,code,order++,all)));
        }
        var date=java.time.LocalDate.of(2026,12,6);
        var created=generatedPlanService.createWorkoutPlan(userId,"Template collection",null,date,requests);
        templateEntityManager.flush();
        Long planId=created.getId();
        templateEntityManager.clear();
        var detail=generatedPlanService.getWorkoutPlanDetail(userId,planId);
        assertEquals(13,detail.days().size());
        assertEquals(13L,detail.days().stream().filter(d->d.sourceTemplateVersion()==2).count());
        var conditioning=detail.days().stream().filter(d->d.dayType().name().equals("CONDITIONING")).findFirst().orElseThrow();
        assertEquals(8L,conditioning.plannedExerciseSets());
        assertEquals(2,conditioning.circuits().getFirst().rounds());
        var mixed=detail.days().stream().filter(d->d.dayType().name().equals("MIXED")).findFirst().orElseThrow();
        assertEquals(java.util.List.of(1,5,6),mixed.cardioBlocks().stream().map(c->c.blockOrder()).toList());
        var next=new java.util.ArrayList<com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest>();
        for(var d:detail.days()){
            var node=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.valueToTree(d);
            node.put("sourceDayId",d.id());node.put("preservesTemplateMetadata",true);
            next.add(importRequest(mapper,node));
        }
        var customized=confirmedTemplateDraft(mapper,"fitcore-beginner-mobility",14,all);
        customized.put("name","Movilidad personalizada");
        ((com.fasterxml.jackson.databind.node.ObjectNode)customized.get("templateImport")).put("customized",true);
        ((com.fasterxml.jackson.databind.node.ObjectNode)customized.get("exercises").get(0)).put("sets",2);
        next.add(importRequest(mapper,customized));
        var revised=generatedPlanService.reviseWorkoutPlan(userId,planId,"Edited collection",null,date.plusDays(1),next);
        templateEntityManager.flush();
        assertEquals(14,revised.getWorkoutDays().size());
        var newDay=revised.getWorkoutDays().stream().filter(d->d.getDayOrder()==14).findFirst().orElseThrow();
        assertEquals("Movilidad personalizada",newDay.getName());
        assertEquals("fitcore-beginner-mobility",newDay.getSourceTemplateCode());
        assertEquals(2,newDay.getWorkoutExercises().getFirst().getSets());
        assertEquals(1,templateRepository.findByCodeAndVersion("fitcore-beginner-mobility",2).orElseThrow()
                .getPrimaryExercises().getFirst().getPrescription().getSets());
        org.junit.jupiter.api.Assertions.assertFalse(generatedPlanService.getWorkoutPlanById(userId,planId).isActive());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void rejectsUnconfirmedTemplateChangesAndStaleCreationWithoutReplacingActivePlan(){
        var user=new com.gabri.fitcoreapi.user.domain.User("Template guard","template-editor-guard@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.flush();
        var userId=user.getId();
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,false);
        var date=java.time.LocalDate.of(2026,12,6);
        var inventory=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var confirmed=confirmedTemplateDraft(mapper,"fitcore-beginner-conditioning",1,inventory);
        var altered=confirmed.deepCopy();
        altered.put("name","Unexpected change");
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.createWorkoutPlan(userId,"Invalid",null,date,java.util.List.of(importRequest(mapper,altered))));
        var omitted=confirmed.deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode)omitted.get("templateImport").get("preferences")).remove(0);
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.createWorkoutPlan(userId,"Invalid",null,date,java.util.List.of(importRequest(mapper,omitted))));
        var unavailable=confirmed.deepCopy();
        ((com.fasterxml.jackson.databind.node.ArrayNode)unavailable.get("templateImport").get("inventory")).removeAll();
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.createWorkoutPlan(userId,"Invalid",null,date,java.util.List.of(importRequest(mapper,unavailable))));
        var created=generatedPlanService.createWorkoutPlan(userId,"Original",null,date,java.util.List.of(importRequest(mapper,confirmed)));
        templateEntityManager.flush();
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.createWorkoutPlan(userId,"Stale new plan",null,date,java.util.List.of(importRequest(mapper,confirmed))));
        assertEquals(created.getId(),generatedPlanService.getActiveWorkoutPlan(userId).getId());
        org.junit.jupiter.api.Assertions.assertTrue(created.isActive());
    }


    @Test
    @org.springframework.transaction.annotation.Transactional
    void materializesEveryCurrentTemplateWithIndependentPrescriptionsAndOrigin() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        int order=1;
        for(var type:com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values()){
            String code="fitcore-beginner-"+type.name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
            var source=templateRepository.findByCodeAndVersion(code,2).orElseThrow();
            var selection=new com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService.Selection(code,2,all);
            var first=templateGenerator.materializeDay(selection,order).day();
            var second=templateGenerator.materializeDay(selection,order++).day();
            assertEquals(source.getPlannedPrimarySets(),first.getPlannedExerciseSets());
            assertEquals(source.getOrderedSteps().size(),first.getOrderedSteps().size());
            assertEquals(source.getDayType(),first.getDayType());
            assertEquals(code,first.getSourceTemplateCode());
            assertEquals(2,first.getSourceTemplateVersion());
            org.junit.jupiter.api.Assertions.assertNotSame(first,second);
            org.junit.jupiter.api.Assertions.assertNull(first.getId());
            for(int i=0;i<first.getWorkoutExercises().size();i++){
                var e=first.getWorkoutExercises().get(i);var copy=second.getWorkoutExercises().get(i);
                var original=source.getPrimaryExercises().get(i);
                org.junit.jupiter.api.Assertions.assertNotSame(e,copy);
                assertEquals(original.getVariant().getCode(),e.getExerciseVariant().getCode());
                assertEquals(original.getPrescription().getCountingMode(),e.getCountingMode());
                assertEquals(original.getRationale(),e.getExecutionInstructions());
                assertEquals(original.getRequirementNotes(),e.getRequirementNotes());
                assertEquals(original.getPrescription().getSets(),e.getSets());
                var p=original.getPrescription();
                if(p.getUnit()==com.gabri.fitcoreapi.workout.domain.TrainingPrescription.Unit.SECONDS){
                    assertEquals(p.getTargetMin(),e.getTargetDurationSeconds());
                    assertEquals(p.getTargetMax(),e.getTargetDurationMaxSeconds()==null?e.getTargetDurationSeconds():e.getTargetDurationMaxSeconds());
                    org.junit.jupiter.api.Assertions.assertNull(e.getReps());
                }else{
                    assertEquals(p.getTargetMin(),e.getReps());
                    assertEquals(p.getTargetMax(),e.getRepsMax()==null?e.getReps():e.getRepsMax());
                }
            }
            for(int i=0;i<first.getCardioBlocks().size();i++){
                var p=first.getCardioBlocks().get(i).getPrescription();
                org.junit.jupiter.api.Assertions.assertNotSame(p,second.getCardioBlocks().get(i).getPrescription());
                assertEquals(source.getCardioBlocks().get(i).getPrescription().getDurationMaxSeconds(),p.getDurationMaxSeconds());
            }
            assertEquals(source.getCircuits().size(),first.getCircuits().size());
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void savesGeneratedPlanAndPreservesCuesAcrossRevisionDuplicationAndSessionSnapshot() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Generated plan","generated-plan@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other generated plan","other-generated-plan@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);templateEntityManager.flush();
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var selections=java.util.List.of(
                new com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService.Selection("fitcore-beginner-mobility",2,all),
                new com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService.Selection("fitcore-beginner-conditioning",2,all),
                new com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService.Selection("fitcore-beginner-mixed",2,all),
                new com.gabri.fitcoreapi.workout.service.TemplatePlanGenerationService.Selection("fitcore-beginner-rest",2,all));
        var date=java.time.LocalDate.of(2026,12,6);
        var first=templateGenerator.createInitialPlan(user.getId(),"Generated",null,date,selections).plan();
        var independent=templateGenerator.createInitialPlan(other.getId(),"Independent",null,date,selections).plan();
        templateEntityManager.flush();
        var firstId=first.getId();var otherId=independent.getId();var userId=user.getId();var otherUserId=other.getId();
        templateEntityManager.clear();
        var loaded=generatedPlanService.getWorkoutPlanById(userId,firstId);
        var mobility=loaded.getWorkoutDays().stream().filter(d->d.getDayOrder()==1).findFirst().orElseThrow();
        var exercise=mobility.getWorkoutExercises().stream().filter(e->e.getExerciseOrder()==1).findFirst().orElseThrow();
        String cue=exercise.getExecutionInstructions();
        org.junit.jupiter.api.Assertions.assertTrue(cue.contains("cada dirección"));
        assertEquals("fitcore-beginner-mobility",mobility.getSourceTemplateCode());
        assertEquals(2,mobility.getSourceTemplateVersion());
        var circuit=loaded.getWorkoutDays().stream().filter(d->d.getDayOrder()==2).findFirst().orElseThrow();
        assertEquals(8L,circuit.getPlannedExerciseSets());
        assertEquals(480L,circuit.getCircuits().getFirst().getPlannedRestSeconds());
        var mixed=loaded.getWorkoutDays().stream().filter(d->d.getDayOrder()==3).findFirst().orElseThrow();
        assertEquals(java.util.List.of(1,5,6),mixed.getCardioBlocks().stream().map(b->b.getBlockOrder()).toList());
        var session=new com.gabri.fitcoreapi.workout.domain.WorkoutSession(date,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionCategory.STRENGTH,
                com.gabri.fitcoreapi.workout.domain.WorkoutSessionIntensity.MODERATE,30,null,null);
        session.setUser(loaded.getUser());session.setWorkoutDay(mobility);
        var logged=new com.gabri.fitcoreapi.workout.domain.WorkoutSessionExercise(exercise,exercise.getExerciseVariant(),
                exercise.getRestSeconds(),false,0,0,null,null,null,null);
        session.addSessionExercise(logged);
        assertEquals(cue,logged.getPlannedExecutionInstructions());
        org.junit.jupiter.api.Assertions.assertNull(logged.getNotes());
        templateEntityManager.persist(session);
        templateEntityManager.flush();
        var sessionId=session.getId();
        var detail=generatedPlanService.getWorkoutPlanDetail(userId,firstId);
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        var json=mapper.createArrayNode();
        for(var day:detail.days()){
            var node=mapper.valueToTree(day);
            var object=(com.fasterxml.jackson.databind.node.ObjectNode)node;
            object.put("sourceDayId",day.id());object.put("preservesTemplateMetadata",true);
            json.add(object);
        }
        // Response contains extra read-only fields; use only the request contract.
        mapper.configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,false);
        var requests=mapper.convertValue(json,new com.fasterxml.jackson.core.type.TypeReference<java.util.List<com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest>>(){});
        var revised=generatedPlanService.reviseWorkoutPlan(userId,firstId,"Edited",null,date.plusDays(1),requests);
        var revisedDay=revised.getWorkoutDays().stream().filter(d->d.getDayOrder()==1).findFirst().orElseThrow();
        assertEquals(cue,revisedDay.getWorkoutExercises().getFirst().getExecutionInstructions());
        assertEquals(mobility.getSourceTemplateCode(),revisedDay.getSourceTemplateCode());
        templateEntityManager.flush();
        var duplicate=generatedPlanService.duplicateWorkoutPlan(userId,revised.getId(),"Copy",date.plusDays(2));
        templateEntityManager.flush();
        var duplicateDay=duplicate.getWorkoutDays().stream().filter(d->d.getDayOrder()==1).findFirst().orElseThrow();
        assertEquals(cue,duplicateDay.getWorkoutExercises().getFirst().getExecutionInstructions());
        assertEquals(2,duplicateDay.getSourceTemplateVersion());
        org.junit.jupiter.api.Assertions.assertNotEquals(exercise.getId(),duplicateDay.getWorkoutExercises().getFirst().getId());
        templateEntityManager.clear();
        var restored=templateEntityManager.find(com.gabri.fitcoreapi.workout.domain.WorkoutSession.class,sessionId);
        assertEquals(cue,restored.getSessionExercises().getFirst().getPlannedExecutionInstructions());
        var otherPlan=generatedPlanService.getWorkoutPlanById(otherUserId,otherId);
        org.junit.jupiter.api.Assertions.assertTrue(otherPlan.isActive());
        assertEquals(cue,otherPlan.getWorkoutDays().stream().filter(d->d.getDayOrder()==1).findFirst().orElseThrow()
                .getWorkoutExercises().stream().filter(e->e.getExerciseOrder()==1).findFirst().orElseThrow().getExecutionInstructions());
    }


    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void validatesBothVersionsOfEveryBeginnerTemplateBeforeGeneration() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        int validated=0;
        for(var type:com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values()) {
            String key="fitcore-beginner-"+type.name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
            for(int version=1;version<=2;version++){
                var report=templateValidator.validate(key,version,all);
                org.junit.jupiter.api.Assertions.assertTrue(report.definitionValid(),key+" v"+version+": "+report.issues());
                org.junit.jupiter.api.Assertions.assertTrue(report.readyForGeneration(),key+" v"+version+": "+report.issues());
                assertEquals(version,report.resolution().version());
                validated++;
            }
        }
        assertEquals(26,validated);
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var blocked=templateValidator.validate("fitcore-beginner-full-body",2,home);
        org.junit.jupiter.api.Assertions.assertTrue(blocked.definitionValid());
        org.junit.jupiter.api.Assertions.assertFalse(blocked.readyForGeneration());
        assertEquals(java.util.List.of(3,4,5),blocked.resolution().blockedOrders());
        assertEquals(3L,blocked.issues().stream().filter(i->i.severity()==
                com.gabri.fitcoreapi.workout.service.TemplateValidationService.Severity.BLOCKER).count());
        var circuit=templateValidator.validate("fitcore-beginner-conditioning",2,home);
        org.junit.jupiter.api.Assertions.assertTrue(circuit.readyForGeneration());
        assertEquals(2,circuit.resolution().circuits().getFirst().rounds());
        var mobility=templateValidator.validate("fitcore-beginner-mobility",2,home);
        org.junit.jupiter.api.Assertions.assertFalse(mobility.readyForGeneration());
        assertEquals(java.util.List.of(4),mobility.resolution().blockedOrders());
    }


    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void resolvesSecondVersionWithExplicitEquipmentAndPreservesOriginalDefinitions() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        long options=0;
        var distinct=new java.util.HashSet<String>();
        for(var type:com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values()) {
            String key="fitcore-beginner-"+type.name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
            var v1=templateRepository.findByCodeAndVersion(key,1).orElseThrow();
            var v2=templateRepository.findByCodeAndVersion(key,2).orElseThrow();
            assertEquals(v1.getPlannedPrimarySets(),v2.getPlannedPrimarySets(),key);
            assertEquals(v1.getOrderedSteps().size(),v2.getOrderedSteps().size(),key);
            assertEquals(v1.getCircuits().size(),v2.getCircuits().size(),key);
            assertEquals(v1.getCardioBlocks().size(),v2.getCardioBlocks().size(),key);
            for(var original:v1.getExercises()) {
                var copy=v2.getExercises().stream().filter(e->e.getExerciseOrder()==original.getExerciseOrder()
                        &&e.getOptionOrder()==original.getOptionOrder()).findFirst().orElseThrow();
                assertEquals(original.getVariant().getCode(),copy.getVariant().getCode());
                assertEquals(original.getPrescription().getTargetMin(),copy.getPrescription().getTargetMin());
                assertEquals(original.getPrescription().getTargetMax(),copy.getPrescription().getTargetMax());
                assertEquals(original.getPrescription().getSets(),copy.getPrescription().getSets());
                assertEquals(original.getPrescription().getCountingMode(),copy.getPrescription().getCountingMode());
                assertEquals(original.getPrescription().getRestSeconds(),copy.getPrescription().getRestSeconds());
            }
            options+=v2.getExercises().size();
            v2.getExercises().forEach(e->distinct.add(e.getVariant().getCode()));
            var result=equipmentResolver.resolve(key,2,all);
            org.junit.jupiter.api.Assertions.assertTrue(result.fullyAvailable(),key);
            for(var step:result.steps()) {
                if(step.cardio()==null) {
                    assertEquals(1,step.selected().optionOrder());
                    org.junit.jupiter.api.Assertions.assertTrue(step.options().stream().allMatch(o->
                        o.status()==com.gabri.fitcoreapi.workout.service.TemplateEquipmentResolver.Status.AVAILABLE),key);
                }
            }
        }
        assertEquals(101L,options);
        assertEquals(45,distinct.size());
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.DUMBBELLS,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var full=equipmentResolver.resolve("fitcore-beginner-full-body",2,home);
        org.junit.jupiter.api.Assertions.assertFalse(full.fullyAvailable());
        assertEquals("airSquatBodyweight",full.steps().get(0).selected().variantCode());
        assertEquals("pushUpKneesBodyweight",full.steps().get(1).selected().variantCode());
        assertEquals(java.util.List.of(3,4,5),full.blockedOrders());
        home.add(com.gabri.fitcoreapi.workout.domain.TemplateCapability.INCLINE_BENCH);
        var withBench=equipmentResolver.resolve("fitcore-beginner-full-body",2,home);
        assertEquals("oneArmDumbbellRowChestSupportedIncline",withBench.steps().get(4).selected().variantCode());
        assertEquals("PER_SIDE",withBench.steps().get(4).selected().dose().countingMode());
        assertEquals(java.util.List.of(3,4),withBench.blockedOrders());
        var body=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var conditioning=equipmentResolver.resolve("fitcore-beginner-conditioning",2,body);
        org.junit.jupiter.api.Assertions.assertTrue(conditioning.fullyAvailable());
        assertEquals(2,conditioning.circuits().getFirst().rounds());
        assertEquals(java.util.List.of(4),equipmentResolver.resolve("fitcore-beginner-mobility",2,body).blockedOrders());
        var walk=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.SAFE_WALKING_SURFACE);
        org.junit.jupiter.api.Assertions.assertTrue(equipmentResolver.resolve("fitcore-beginner-cardio",2,walk).fullyAvailable());
        var mixed=equipmentResolver.resolve("fitcore-beginner-mixed",2,walk);
        org.junit.jupiter.api.Assertions.assertTrue(mixed.blockedOrders().containsAll(java.util.List.of(5,6)));
        org.junit.jupiter.api.Assertions.assertTrue(equipmentResolver.resolve("fitcore-beginner-rest",2,java.util.Set.of()).fullyAvailable());
        org.junit.jupiter.api.Assertions.assertFalse(equipmentResolver.resolve("fitcore-beginner-cardio",2,java.util.Set.of()).fullyAvailable());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void loadsAllThirteenSeededBeginnerTemplatesWithExactAuditedOptions() throws Exception {
        var resource = new org.springframework.core.io.ClassPathResource("fitcore/beginner-template-catalog-audit.psv");
        java.util.List<String> expectedOptions;
        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(
                resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8))) {
            expectedOptions=reader.lines().skip(1).sorted().toList();
        }
        var actualOptions=new java.util.ArrayList<String>();
        var expectedSets=java.util.Map.ofEntries(
                java.util.Map.entry("PUSH",10L),java.util.Map.entry("PULL",8L),java.util.Map.entry("LEGS",10L),
                java.util.Map.entry("UPPER",12L),java.util.Map.entry("LOWER",10L),java.util.Map.entry("FULL_BODY",12L),
                java.util.Map.entry("ARMS",8L),java.util.Map.entry("CORE",8L),java.util.Map.entry("CONDITIONING",8L),
                java.util.Map.entry("MOBILITY",4L),java.util.Map.entry("MIXED",6L),
                java.util.Map.entry("REST",0L),java.util.Map.entry("CARDIO",0L));
        var templates=new java.util.HashMap<String,com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate>();
        for(var type:com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values()) {
            String key="fitcore-beginner-"+type.name().toLowerCase(java.util.Locale.ROOT).replace('_','-');
            var template=templateRepository.findByCodeAndVersion(key,1).orElseThrow();
            templates.put(type.name(),template);
            assertEquals(type,template.getDayType());
            assertEquals("BEGINNER",template.getExperienceLevel().name());
            assertEquals(expectedSets.get(type.name()).longValue(),template.getPlannedPrimarySets());
            var steps=template.getOrderedSteps();
            assertEquals(java.util.stream.IntStream.rangeClosed(1,steps.size()).boxed().toList(),
                    steps.stream().map(s->s.order()).toList());
            for(var e:template.getExercises()){
                var d=e.getPrescription();
                actualOptions.add(String.join("|",type.name(),Integer.toString(e.getExerciseOrder()),
                        Integer.toString(e.getOptionOrder()),e.getVariant().getCode(),d.getUnit().name(),d.getCountingMode().name()));
                org.junit.jupiter.api.Assertions.assertTrue(!e.getRequirementNotes().isBlank());
                int expectedDose=type.name().equals("MOBILITY")||type.name().equals("CONDITIONING")?1:2;
                assertEquals(expectedDose,d.getSets());
                if(d.getUnit().name().equals("SECONDS")||type.name().equals("MOBILITY")||type.name().equals("CONDITIONING")){
                    org.junit.jupiter.api.Assertions.assertNull(d.getTargetRirMin());
                    org.junit.jupiter.api.Assertions.assertNull(d.getTargetRirMax());
                }else{
                    assertEquals(3,d.getTargetRirMin());assertEquals(4,d.getTargetRirMax());
                }
            }
            assertEquals(type.name().equals("CONDITIONING")?1:0,template.getCircuits().size());
            assertEquals(type.name().equals("CARDIO")||type.name().equals("MIXED")?3:0,template.getCardioBlocks().size());
            for(var block:template.getCardioBlocks()){
                org.junit.jupiter.api.Assertions.assertNull(block.getPrescription().getTargetDistanceMeters());
                org.junit.jupiter.api.Assertions.assertNotEquals("VIGOROUS",block.getPrescription().getIntensity().name());
            }
        }
        assertEquals(13,templates.size());
        assertEquals(expectedOptions,actualOptions.stream().sorted().toList());
        assertEquals(0,templates.get("REST").getOrderedSteps().size());
        var core=templates.get("CORE").getPrimaryExercises();
        assertEquals(15,core.get(2).getPrescription().getTargetMin());
        assertEquals(25,core.get(2).getPrescription().getTargetMax());
        assertEquals(20,core.get(3).getPrescription().getTargetMax());
        var lower=templates.get("LOWER").getOrderedSteps().get(3).options();
        assertEquals(6,lower.getFirst().getPrescription().getTargetMin());
        assertEquals(8,lower.getFirst().getPrescription().getTargetMax());
        assertEquals(8,lower.getLast().getPrescription().getTargetMin());
        assertEquals(12,lower.getLast().getPrescription().getTargetMax());
        var mobility=templates.get("MOBILITY").getPrimaryExercises().getFirst();
        assertEquals(12,mobility.getPrescription().getTargetMin());
        assertEquals(20,mobility.getPrescription().getTargetMax());
        org.junit.jupiter.api.Assertions.assertTrue(mobility.getRationale().contains("cada dirección"));
        var conditioning=templates.get("CONDITIONING");
        assertEquals(1,conditioning.getExecutionBlocks().size());
        var circuit=conditioning.getCircuits().getFirst();
        assertEquals(2,circuit.getRounds());
        assertEquals(480L,circuit.getPlannedRestSeconds());
        assertEquals(java.util.List.of(8,5,10,10),conditioning.getPrimaryExercises().stream()
                .map(e->e.getPrescription().getTargetMin()).toList());
        assertEquals(java.util.List.of(10,8,12,15),conditioning.getPrimaryExercises().stream()
                .map(e->e.getPrescription().getTargetMax()).toList());
        org.junit.jupiter.api.Assertions.assertTrue(conditioning.getExercises().stream()
                .allMatch(e->e.getPrescription().getRestSeconds()==0));
        var cardio=templates.get("CARDIO").getCardioBlocks();
        assertEquals(java.util.List.of(300,600,300),cardio.stream().map(b->b.getPrescription().getDurationMinSeconds()).toList());
        assertEquals(java.util.List.of(300,1200,300),cardio.stream().map(b->b.getPrescription().getDurationMaxSeconds()).toList());
        assertEquals(java.util.List.of("WARM_UP","MAIN","COOL_DOWN"),cardio.stream().map(b->b.getPrescription().getPhase().name()).toList());
        var mixed=templates.get("MIXED");
        assertEquals(java.util.List.of(1,5,6),mixed.getCardioBlocks().stream().map(b->b.getBlockOrder()).toList());
        assertEquals(java.util.List.of("WALK","STATIONARY_BIKE","STATIONARY_BIKE"),
                mixed.getCardioBlocks().stream().map(b->b.getPrescription().getModality().name()).toList());
        assertEquals(java.util.List.of(300,900,300),mixed.getCardioBlocks().stream().map(b->b.getPrescription().getDurationMaxSeconds()).toList());
        assertEquals(java.util.List.of(150,150,120),mixed.getPrimaryExercises().stream()
                .map(e->e.getPrescription().getRestSeconds()).toList());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void auditsEveryBeginnerTemplateCatalogReferenceAgainstMigratedDatabase() throws Exception {
        var resource = new org.springframework.core.io.ClassPathResource("fitcore/beginner-template-catalog-audit.psv");
        var lines = new java.io.BufferedReader(new java.io.InputStreamReader(
                resource.getInputStream(), java.nio.charset.StandardCharsets.UTF_8));
        java.util.List<String> records;
        try (lines) { records = lines.lines().skip(1).toList(); }
        var codes = new java.util.HashSet<String>();
        var primaryCounts = new java.util.EnumMap<com.gabri.fitcoreapi.workout.domain.WorkoutDayType,Long>(
                com.gabri.fitcoreapi.workout.domain.WorkoutDayType.class);
        var errors = new java.util.ArrayList<String>();
        var slots = new java.util.HashMap<String,java.util.List<Integer>>();
        for (String line : records) {
            var row = line.split("\\|", -1);
            var type = com.gabri.fitcoreapi.workout.domain.WorkoutDayType.valueOf(row[0]);
            int step = Integer.parseInt(row[1]), option = Integer.parseInt(row[2]);
            codes.add(row[3]);
            slots.computeIfAbsent(row[0]+":"+step, ignored -> new java.util.ArrayList<>()).add(option);
            if(option==1) primaryCounts.merge(type,1L,Long::sum);
            var variant = variantRepository.findByCodeAndActiveTrue(row[3]).orElse(null);
            if(variant==null){errors.add(line+": missing or inactive variant");continue;}
            if(!variant.getExercise().isActive())errors.add(line+": inactive exercise");
            if(variant.isRequiresCaution())errors.add(line+": requires caution");
            if(!row[4].equals(variant.getExercise().getDefaultUnit()))errors.add(line+": unit mismatch");
            if(row[5].equals("PER_SIDE") && !java.util.Set.of("UNILATERAL","ALTERNATING","ISO_LATERAL")
                    .contains(variant.getLaterality().name())) errors.add(line+": incompatible laterality");
            if(type.name().equals("MOBILITY") !=
                    (variant.getExercise().getExerciseCategory()==com.gabri.fitcoreapi.exercise.domain.ExerciseCategory.MOBILITY))
                errors.add(line+": mobility category mismatch");
        }
        for(var entry:slots.entrySet()){
            var orders=entry.getValue().stream().sorted().toList();
            if(!orders.equals(java.util.stream.IntStream.rangeClosed(1,orders.size()).boxed().toList()))
                errors.add(entry.getKey()+": noncontiguous option order");
        }
        org.junit.jupiter.api.Assertions.assertTrue(errors.isEmpty(),String.join("\n",errors));
        assertEquals(40,codes.size());
        assertEquals(74,records.size());
        assertEquals(50,slots.size());
        var expected=java.util.Map.ofEntries(
                java.util.Map.entry("PUSH",5L),java.util.Map.entry("PULL",4L),java.util.Map.entry("LEGS",5L),
                java.util.Map.entry("UPPER",6L),java.util.Map.entry("LOWER",5L),java.util.Map.entry("FULL_BODY",6L),
                java.util.Map.entry("ARMS",4L),java.util.Map.entry("CORE",4L),java.util.Map.entry("CONDITIONING",4L),
                java.util.Map.entry("MOBILITY",4L),java.util.Map.entry("MIXED",3L),
                java.util.Map.entry("REST",0L),java.util.Map.entry("CARDIO",0L));
        assertEquals(expected.size(),com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values().length);
        for(var type:com.gabri.fitcoreapi.workout.domain.WorkoutDayType.values())
            assertEquals(expected.get(type.name()),primaryCounts.getOrDefault(type,0L),type.name());
        assertEquals("WALL",variantRepository.findByCodeAndActiveTrue("ankleDorsiflexionMobilityBodyweightWall")
                .orElseThrow().getRequiredFacility().name());
        org.junit.jupiter.api.Assertions.assertTrue(variantRepository.findByCodeAndActiveTrue("romanianDeadliftDumbbellStanding")
                .orElseThrow().isRequiresCaution());
        assertEquals("WALL",variantRepository.findByCodeAndActiveTrue("wallSlideBodyweight")
                .orElseThrow().getRequiredFacility().name());
    }

    @Test
    void seedsFourBasicMobilityVariantsWithoutInventingStrengthActivation() {
        assertEquals(4, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.exercise_category='MOBILITY' AND v.active AND e.active AND v.is_default
                  AND e.default_unit='REPETITIONS' AND e.calories_estimation_type='NONE'
                  AND v.equipment='BODYWEIGHT' AND v.primary_focus='MOBILITY_CONTROL'
                  AND NOT v.allows_added_weight AND NOT v.requires_caution
                """, Integer.class));
        assertEquals("WALL", jdbcTemplate.queryForObject("SELECT required_facility FROM exercise_variants WHERE code='ankleDorsiflexionMobilityBodyweightWall'", String.class));
        assertEquals(3, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.exercise_category='MOBILITY' AND v.laterality IN ('UNILATERAL','ALTERNATING')
                """, Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exercise_muscle_activations a JOIN exercise_variants v ON v.id=a.exercise_variant_id
                JOIN exercises e ON e.id=v.exercise_id WHERE e.exercise_category='MOBILITY'
                """, Integer.class));
    }

    @Test
    void seedsChestVariantsAndKeepsStableDefaults() {
        Integer chestCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'CHEST'
                """, Integer.class);
        assertEquals(32, chestCount);

        Integer lowInclines = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants
                WHERE bench_angle = 'LOW_INCLINE' AND code IN (
                  'benchPressBarbellLowInclineMediumGrip',
                  'benchPressDumbbellLowInclineNeutralGrip',
                  'benchPressSmithLowInclineMediumGrip'
                )
                """, Integer.class);
        assertEquals(3, lowInclines);

        Integer newVariantsWithoutActivation = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                WHERE v.code IN (
                  'benchPressBarbellInclineMediumGrip',
                  'benchPressDumbbellInclineNeutralGrip',
                  'benchPressDumbbellInclinePronatedGrip',
                  'benchPressSmithFlatMediumGrip',
                  'benchPressSmithInclineMediumGrip',
                  'benchPressBarbellDeclineMediumGrip',
                  'benchPressDumbbellDeclineNeutralGrip',
                  'benchPressDumbbellFlatPronatedGrip',
                  'benchPressBarbellLowInclineMediumGrip',
                  'benchPressDumbbellLowInclineNeutralGrip',
                  'benchPressSmithLowInclineMediumGrip',
                  'chestFlyDumbbellFlat', 'chestFlyDumbbellIncline',
                  'chestFlyCableLowToHigh', 'chestFlyCableHighToLow',
                  'chestFlyCableSeated',
                  'chestPressMachineInclinePronatedMediumGrip',
                  'chestPressMachineDeclinePronatedMediumGrip',
                  'chestPressMachinePlateLoadedFlatNeutralGrip'
                ) AND NOT EXISTS (
                  SELECT 1 FROM exercise_muscle_activations a
                  WHERE a.exercise_variant_id = v.id AND a.role = 'PRIMARY'
                )
                """, Integer.class);
        assertEquals(0, newVariantsWithoutActivation);

        Integer missingDefault = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM exercises e
                WHERE EXISTS (
                  SELECT 1 FROM exercise_variants v
                  WHERE v.exercise_id = e.id AND v.active = true
                ) AND NOT EXISTS (
                  SELECT 1 FROM exercise_variants v
                  WHERE v.exercise_id = e.id AND v.active = true AND v.is_default = true
                )
                """, Integer.class);
        assertEquals(0, missingDefault);

        Integer chestDefaults = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'CHEST' AND v.active AND v.is_default
                """, Integer.class);
        assertEquals(5, chestDefaults);

        Boolean benchDefault = jdbcTemplate.queryForObject("""
                SELECT is_default FROM exercise_variants
                WHERE code = 'benchPressBarbellFlatMediumGrip'
                """, Boolean.class);
        assertEquals(Boolean.TRUE, benchDefault);
    }

    @Test
    void seedsBackVariantsWithQualitativeActivationsAndStableDefaults() {
        Integer backVariants = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'BACK'
                """, Integer.class);
        assertEquals(40, backVariants);

        // V15 ya utilizaba mapping_version=5 para dominadas. Contar solo los
        // codigos introducidos por V21 evita mezclar historiales de mapeo.
        Integer v21Variants = jdbcTemplate.queryForObject("""
                SELECT COUNT(DISTINCT v.id)
                FROM exercise_variants v
                JOIN exercise_muscle_activations a ON a.exercise_variant_id = v.id
                WHERE a.mapping_version = 5 AND v.code IN (
                    'latPulldownSingleArmKneelingNeutralGrip',
                    'seatedCableRowPronatedWideGrip',
                    'seatedCableRowSupinatedMediumGrip',
                    'seatedCableRowSingleArmNeutralGrip',
                    'machineRowSelectorisedNeutralMediumGrip',
                    'machineRowUnilateralNeutralGrip',
                    'barbellRowPronatedWideGripToUpperChest',
                    'barbellRowPronatedMediumGripToHip',
                    'oneArmDumbbellRowFreeNeutralGrip',
                    'oneArmDumbbellRowChestSupportedIncline',
                    'straightArmPulldownCableSingleArm',
                    'shrugDumbbellStanding',
                    'shrugMachineStanding'
                )
                """, Integer.class);
        assertEquals(13, v21Variants);

        Integer v21Activations = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations a
                JOIN exercise_variants v ON v.id = a.exercise_variant_id
                WHERE a.mapping_version = 5 AND v.code IN (
                    'latPulldownSingleArmKneelingNeutralGrip',
                    'seatedCableRowPronatedWideGrip',
                    'seatedCableRowSupinatedMediumGrip',
                    'seatedCableRowSingleArmNeutralGrip',
                    'machineRowSelectorisedNeutralMediumGrip',
                    'machineRowUnilateralNeutralGrip',
                    'barbellRowPronatedWideGripToUpperChest',
                    'barbellRowPronatedMediumGripToHip',
                    'oneArmDumbbellRowFreeNeutralGrip',
                    'oneArmDumbbellRowChestSupportedIncline',
                    'straightArmPulldownCableSingleArm',
                    'shrugDumbbellStanding',
                    'shrugMachineStanding'
                )
                """, Integer.class);
        assertEquals(69, v21Activations);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                WHERE EXISTS (
                    SELECT 1 FROM exercise_muscle_activations a
                    WHERE a.exercise_variant_id = v.id AND a.mapping_version = 5
                ) AND NOT EXISTS (
                    SELECT 1 FROM exercise_muscle_activations a
                    WHERE a.exercise_variant_id = v.id AND a.role = 'PRIMARY'
                )
                """, Integer.class);
        assertEquals(0, missingPrimary);

        Integer backDefaults = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'BACK' AND v.active AND v.is_default
                """, Integer.class);
        assertEquals(8, backDefaults);

        Integer pullUps = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.code = 'pullUp'
                """, Integer.class);
        assertEquals(9, pullUps);

        Boolean preferredRow = jdbcTemplate.queryForObject("""
                SELECT is_default FROM exercise_variants
                WHERE code = 'seatedCableRowNeutralGrip'
                """, Boolean.class);
        assertEquals(Boolean.TRUE, preferredRow);

        Boolean preferredPulldown = jdbcTemplate.queryForObject("""
                SELECT is_default FROM exercise_variants
                WHERE code = 'latPulldownPronatedMediumGripToChest'
                """, Boolean.class);
        assertEquals(Boolean.TRUE, preferredPulldown);
    }


    @Test
    void seedsShoulderVariantsAndAuditsPreviousMuscleGroups() {
        Integer newShoulderVariants = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants
                WHERE code IN ('overheadPressDumbbellStanding', 'overheadPressDumbbellSeated', 'overheadPressSmithSeated', 'overheadPressMachineSeated', 'lateralRaiseCableUnilateralStanding', 'lateralRaiseMachineSeated', 'lateralRaiseDumbbellSeated', 'frontRaiseCableStanding', 'frontRaisePlateStanding', 'rearDeltFlyDumbbellBentOver', 'rearDeltFlyCableStanding', 'rearDeltFlyDumbbellChestSupportedIncline', 'facePullBandStanding')
                """, Integer.class);
        assertEquals(13, newShoulderVariants);

        Integer shoulderCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'SHOULDERS' AND v.active AND e.exercise_category <> 'MOBILITY'
                """, Integer.class);
        assertEquals(18, shoulderCount);

        Integer mappings = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations a
                JOIN exercise_variants v ON v.id = a.exercise_variant_id
                WHERE v.code IN ('overheadPressDumbbellStanding', 'overheadPressDumbbellSeated', 'overheadPressSmithSeated', 'overheadPressMachineSeated', 'lateralRaiseCableUnilateralStanding', 'lateralRaiseMachineSeated', 'lateralRaiseDumbbellSeated', 'frontRaiseCableStanding', 'frontRaisePlateStanding', 'rearDeltFlyDumbbellBentOver', 'rearDeltFlyCableStanding', 'rearDeltFlyDumbbellChestSupportedIncline', 'facePullBandStanding') AND a.mapping_version = 6
                """, Integer.class);
        assertEquals(63, mappings);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                WHERE v.code IN ('overheadPressDumbbellStanding', 'overheadPressDumbbellSeated', 'overheadPressSmithSeated', 'overheadPressMachineSeated', 'lateralRaiseCableUnilateralStanding', 'lateralRaiseMachineSeated', 'lateralRaiseDumbbellSeated', 'frontRaiseCableStanding', 'frontRaisePlateStanding', 'rearDeltFlyDumbbellBentOver', 'rearDeltFlyCableStanding', 'rearDeltFlyDumbbellChestSupportedIncline', 'facePullBandStanding') AND NOT EXISTS (
                    SELECT 1 FROM exercise_muscle_activations a
                    WHERE a.exercise_variant_id = v.id AND a.role = 'PRIMARY'
                )
                """, Integer.class);
        assertEquals(0, missingPrimary);

        String uprightDipAngle = jdbcTemplate.queryForObject("""
                SELECT bench_angle FROM exercise_variants
                WHERE code = 'dipBodyweightUpright'
                """, String.class);
        assertEquals("NOT_APPLICABLE", uprightDipAngle);

        Integer existingCounts = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group IN ('CHEST','BACK') AND v.active
                """, Integer.class);
        assertEquals(72, existingCounts);

        Integer shoulderDefaults = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'SHOULDERS' AND v.active AND e.exercise_category <> 'MOBILITY' AND v.is_default
                """, Integer.class);
        assertEquals(5, shoulderDefaults);
    }


    @Test
    void seedsBicepsAndTricepsVariantsWithValidMuscleMappings() {
        Integer newVariants = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants
                WHERE code IN ('bicepsCurlBarbellStanding', 'bicepsCurlEzBarStanding', 'bicepsCurlDumbbellInclineSeated', 'bicepsCurlDumbbellPreacherSeated', 'bicepsCurlCableStanding', 'bicepsCurlDumbbellConcentrationSeated', 'hammerCurlCableRopeStanding', 'hammerCurlDumbbellSeated', 'reverseCurlBarbellStanding', 'reverseCurlCableStanding', 'tricepsPushdownCableStraightBar', 'tricepsPushdownCableVBar', 'tricepsPushdownCableSingleArm', 'overheadTricepsExtensionDumbbellSeated', 'overheadTricepsExtensionEzBarSeated', 'overheadTricepsExtensionCableSingleArm', 'lyingTricepsExtensionDumbbellFlat', 'lyingTricepsExtensionEzBarIncline')
                """, Integer.class);
        assertEquals(18, newVariants);

        Integer mapped = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations a
                JOIN exercise_variants v ON v.id = a.exercise_variant_id
                WHERE a.mapping_version = 7 AND v.code IN ('bicepsCurlBarbellStanding', 'bicepsCurlEzBarStanding', 'bicepsCurlDumbbellInclineSeated', 'bicepsCurlDumbbellPreacherSeated', 'bicepsCurlCableStanding', 'bicepsCurlDumbbellConcentrationSeated', 'hammerCurlCableRopeStanding', 'hammerCurlDumbbellSeated', 'reverseCurlBarbellStanding', 'reverseCurlCableStanding', 'tricepsPushdownCableStraightBar', 'tricepsPushdownCableVBar', 'tricepsPushdownCableSingleArm', 'overheadTricepsExtensionDumbbellSeated', 'overheadTricepsExtensionEzBarSeated', 'overheadTricepsExtensionCableSingleArm', 'lyingTricepsExtensionDumbbellFlat', 'lyingTricepsExtensionEzBarIncline')
                """, Integer.class);
        assertEquals(77, mapped);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v WHERE v.code IN ('bicepsCurlBarbellStanding', 'bicepsCurlEzBarStanding', 'bicepsCurlDumbbellInclineSeated', 'bicepsCurlDumbbellPreacherSeated', 'bicepsCurlCableStanding', 'bicepsCurlDumbbellConcentrationSeated', 'hammerCurlCableRopeStanding', 'hammerCurlDumbbellSeated', 'reverseCurlBarbellStanding', 'reverseCurlCableStanding', 'tricepsPushdownCableStraightBar', 'tricepsPushdownCableVBar', 'tricepsPushdownCableSingleArm', 'overheadTricepsExtensionDumbbellSeated', 'overheadTricepsExtensionEzBarSeated', 'overheadTricepsExtensionCableSingleArm', 'lyingTricepsExtensionDumbbellFlat', 'lyingTricepsExtensionEzBarIncline')
                AND NOT EXISTS (SELECT 1 FROM exercise_muscle_activations a
                    WHERE a.exercise_variant_id = v.id AND a.role = 'PRIMARY')
                """, Integer.class);
        assertEquals(0, missingPrimary);

        Integer biceps = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'BICEPS' AND v.active
                """, Integer.class);
        Integer triceps = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group = 'TRICEPS' AND v.active
                """, Integer.class);
        assertEquals(13, biceps);
        assertEquals(11, triceps);

        Integer armDefaults = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id = v.exercise_id
                WHERE e.main_muscle_group IN ('BICEPS','TRICEPS') AND v.active AND v.is_default
                """, Integer.class);
        assertEquals(6, armDefaults);

        String preacherSupport = jdbcTemplate.queryForObject("""
                SELECT support_type FROM exercise_variants
                WHERE code = 'bicepsCurlDumbbellPreacherSeated'
                """, String.class);
        assertEquals("BENCH_SUPPORTED", preacherSupport);
    }


    @Test
    void seedsLowerBodyV24AndReclassifiesHipAdduction() {
        Integer v24 = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants WHERE code IN ('backSquatSmithStanding', 'frontSquatSmithStanding', 'frontSquatDumbbellStanding', 'hackSquatMachineNarrowFeet', 'hackSquatMachineHighFeet', 'legPressMachineSingleLeg', 'legPressMachineSelectorizedSeated', 'lungeDumbbellForward', 'lungeDumbbellWalking', 'lungeBarbellReverse', 'lungeBodyweightReverse', 'splitSquatDumbbellStandard', 'bulgarianSplitSquatSmith', 'splitSquatBarbellStandard', 'bulgarianSplitSquatBodyweight', 'legExtensionMachineSingleLeg', 'hipThrustMachinePlateLoaded', 'hipThrustSmithBenchSupported', 'hipThrustDumbbellBenchSupported', 'hipThrustBodyweightBenchSupported', 'gluteKickbackMachineStanding', 'gluteKickbackBandQuadruped', 'gluteKickbackBodyweightQuadruped', 'hipAbductionCableStandingSingleLeg', 'hipAbductionBandStanding')
                """, Integer.class);
        assertEquals(25, v24);

        Integer mappings = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations a
                JOIN exercise_variants v ON v.id = a.exercise_variant_id
                WHERE v.code IN ('backSquatSmithStanding', 'frontSquatSmithStanding', 'frontSquatDumbbellStanding', 'hackSquatMachineNarrowFeet', 'hackSquatMachineHighFeet', 'legPressMachineSingleLeg', 'legPressMachineSelectorizedSeated', 'lungeDumbbellForward', 'lungeDumbbellWalking', 'lungeBarbellReverse', 'lungeBodyweightReverse', 'splitSquatDumbbellStandard', 'bulgarianSplitSquatSmith', 'splitSquatBarbellStandard', 'bulgarianSplitSquatBodyweight', 'legExtensionMachineSingleLeg', 'hipThrustMachinePlateLoaded', 'hipThrustSmithBenchSupported', 'hipThrustDumbbellBenchSupported', 'hipThrustBodyweightBenchSupported', 'gluteKickbackMachineStanding', 'gluteKickbackBandQuadruped', 'gluteKickbackBodyweightQuadruped', 'hipAbductionCableStandingSingleLeg', 'hipAbductionBandStanding') AND a.mapping_version = 8
                """, Integer.class);
        assertEquals(109, mappings);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v WHERE v.code IN ('backSquatSmithStanding', 'frontSquatSmithStanding', 'frontSquatDumbbellStanding', 'hackSquatMachineNarrowFeet', 'hackSquatMachineHighFeet', 'legPressMachineSingleLeg', 'legPressMachineSelectorizedSeated', 'lungeDumbbellForward', 'lungeDumbbellWalking', 'lungeBarbellReverse', 'lungeBodyweightReverse', 'splitSquatDumbbellStandard', 'bulgarianSplitSquatSmith', 'splitSquatBarbellStandard', 'bulgarianSplitSquatBodyweight', 'legExtensionMachineSingleLeg', 'hipThrustMachinePlateLoaded', 'hipThrustSmithBenchSupported', 'hipThrustDumbbellBenchSupported', 'hipThrustBodyweightBenchSupported', 'gluteKickbackMachineStanding', 'gluteKickbackBandQuadruped', 'gluteKickbackBodyweightQuadruped', 'hipAbductionCableStandingSingleLeg', 'hipAbductionBandStanding')
                AND NOT EXISTS (
                    SELECT 1 FROM exercise_muscle_activations a
                    WHERE a.exercise_variant_id = v.id AND a.role = 'PRIMARY'
                )
                """, Integer.class);
        assertEquals(0, missingPrimary);

        Integer quadriceps = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='QUADRICEPS' AND v.active
                """, Integer.class);
        Integer glutes = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='GLUTES' AND v.active AND e.exercise_category <> 'MOBILITY'
                """, Integer.class);
        assertEquals(27, quadriceps);
        assertEquals(13, glutes);

        String adductorsGroup = jdbcTemplate.queryForObject("""
                SELECT main_muscle_group FROM exercises WHERE code='hipAdduction'
                """, String.class);
        assertEquals("ADDUCTORS", adductorsGroup);

        Integer defaultCount = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.code IN ('backSquat','frontSquat','hackSquat','legPress','lunge','splitSquat',
                                 'legExtension','hipThrust','gluteKickback','hipAbduction','hipAdduction')
                    AND v.active AND v.is_default
                """, Integer.class);
        assertEquals(11, defaultCount);
    }


    @Test
    void seedsHamstringsAndCalvesInV25WithStableDefaults() {
        Integer newVariants = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants WHERE code IN ('romanianDeadliftDumbbellStanding', 'romanianDeadliftDumbbellSingleLeg', 'romanianDeadliftSmithStanding', 'goodMorningSmithStanding', 'legCurlMachineSeatedUnilateral', 'legCurlMachineProneUnilateral', 'legCurlMachineStandingSingleLeg', 'legCurlCableStandingSingleLeg', 'legCurlBandStandingSingleLeg', 'nordicHamstringCurlBodyweightEccentric', 'nordicHamstringCurlBandAssisted', 'standingCalfRaiseSmithStanding', 'standingCalfRaiseDumbbellSingleLeg', 'standingCalfRaiseMachineStanding', 'standingCalfRaiseBodyweightSingleLeg', 'seatedCalfRaiseDumbbellSeated', 'seatedCalfRaisePlateSeated', 'calfPressLegPressMachinePlateLoaded', 'calfPressLegPressMachineSingleLeg', 'calfPressLegPressMachineSelectorized')
                """, Integer.class);
        assertEquals(20, newVariants);

        Integer mappings = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations a
                JOIN exercise_variants v ON v.id=a.exercise_variant_id
                WHERE a.mapping_version=9 AND v.code IN ('romanianDeadliftDumbbellStanding', 'romanianDeadliftDumbbellSingleLeg', 'romanianDeadliftSmithStanding', 'goodMorningSmithStanding', 'legCurlMachineSeatedUnilateral', 'legCurlMachineProneUnilateral', 'legCurlMachineStandingSingleLeg', 'legCurlCableStandingSingleLeg', 'legCurlBandStandingSingleLeg', 'nordicHamstringCurlBodyweightEccentric', 'nordicHamstringCurlBandAssisted', 'standingCalfRaiseSmithStanding', 'standingCalfRaiseDumbbellSingleLeg', 'standingCalfRaiseMachineStanding', 'standingCalfRaiseBodyweightSingleLeg', 'seatedCalfRaiseDumbbellSeated', 'seatedCalfRaisePlateSeated', 'calfPressLegPressMachinePlateLoaded', 'calfPressLegPressMachineSingleLeg', 'calfPressLegPressMachineSelectorized')
                """, Integer.class);
        assertEquals(59, mappings);

        Integer hamstrings = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='HAMSTRINGS' AND v.active
                """, Integer.class);
        Integer calves = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='CALVES' AND v.active AND e.exercise_category <> 'MOBILITY'
                """, Integer.class);
        assertEquals(15, hamstrings);
        assertEquals(11, calves);

        String deadliftGroup = jdbcTemplate.queryForObject("""
                SELECT main_muscle_group FROM exercises WHERE code='deadlift'
                """, String.class);
        assertEquals("FULL_BODY", deadliftGroup);

        Integer deadliftVariants = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v
                JOIN exercises e ON e.id=v.exercise_id
                WHERE e.code='deadlift' AND v.active
                """, Integer.class);
        assertEquals(3, deadliftVariants);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v WHERE v.code IN ('romanianDeadliftDumbbellStanding', 'romanianDeadliftDumbbellSingleLeg', 'romanianDeadliftSmithStanding', 'goodMorningSmithStanding', 'legCurlMachineSeatedUnilateral', 'legCurlMachineProneUnilateral', 'legCurlMachineStandingSingleLeg', 'legCurlCableStandingSingleLeg', 'legCurlBandStandingSingleLeg', 'nordicHamstringCurlBodyweightEccentric', 'nordicHamstringCurlBandAssisted', 'standingCalfRaiseSmithStanding', 'standingCalfRaiseDumbbellSingleLeg', 'standingCalfRaiseMachineStanding', 'standingCalfRaiseBodyweightSingleLeg', 'seatedCalfRaiseDumbbellSeated', 'seatedCalfRaisePlateSeated', 'calfPressLegPressMachinePlateLoaded', 'calfPressLegPressMachineSingleLeg', 'calfPressLegPressMachineSelectorized')
                AND NOT EXISTS (
                    SELECT 1 FROM exercise_muscle_activations a
                    WHERE a.exercise_variant_id=v.id AND a.role='PRIMARY'
                )
                """, Integer.class);
        assertEquals(0, missingPrimary);

        Integer defaults = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.code IN (
                    'romanianDeadlift','deadlift','goodMorning','legCurl','nordicHamstringCurl',
                    'standingCalfRaise','seatedCalfRaise','calfPressLegPress'
                ) AND v.active AND v.is_default
                """, Integer.class);
        assertEquals(8, defaults);

        String nordicSupport = jdbcTemplate.queryForObject("""
                SELECT support_type FROM exercise_variants
                WHERE code='nordicHamstringCurlBandAssisted'
                """, String.class);
        assertEquals("FLOOR_SUPPORTED", nordicSupport);
    }


    @Test
    void seedsCoreByMovementPatternInV26() {
        Integer variants = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='CORE' AND v.active AND e.exercise_category <> 'MOBILITY'
                """, Integer.class);
        assertEquals(27, variants);

        Integer families = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercises WHERE main_muscle_group='CORE' AND active AND exercise_category <> 'MOBILITY'
                """, Integer.class);
        assertEquals(11, families);

        Integer newMappings = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations WHERE mapping_version=10
                """, Integer.class);
        assertEquals(70, newMappings);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='CORE' AND v.active AND e.exercise_category <> 'MOBILITY'
                  AND NOT EXISTS (SELECT 1 FROM exercise_muscle_activations a
                                  WHERE a.exercise_variant_id=v.id AND a.role='PRIMARY')
                """, Integer.class);
        assertEquals(0, missingPrimary);

        Integer activeDefaults = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='CORE' AND v.active AND e.exercise_category <> 'MOBILITY' AND v.is_default
                """, Integer.class);
        assertEquals(11, activeDefaults);

        String pallofPattern = jdbcTemplate.queryForObject("""
                SELECT movement_pattern FROM exercises WHERE code='pallofPress'
                """, String.class);
        String woodchopperPattern = jdbcTemplate.queryForObject("""
                SELECT movement_pattern FROM exercises WHERE code='woodchopper'
                """, String.class);
        assertEquals("ANTI_ROTATION", pallofPattern);
        assertEquals("TRUNK_ROTATION", woodchopperPattern);

        String sidePlankUnit = jdbcTemplate.queryForObject("""
                SELECT default_unit FROM exercises WHERE code='sidePlank'
                """, String.class);
        assertEquals("SECONDS", sidePlankUnit);

        String visibleHangingName = jdbcTemplate.queryForObject("""
                SELECT name FROM exercise_variants WHERE code='legRaiseHanging'
                """, String.class);
        assertEquals("Elevación de piernas colgado", visibleHangingName);
    }


    @Test
    void seedsForearmAndGripFamiliesInV27WithoutSyntheticMuscleRegions() {
        Integer families=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercises WHERE main_muscle_group='FOREARMS' AND active
                """, Integer.class);
        assertEquals(7,families);
        Integer variants=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='FOREARMS' AND v.active
                """, Integer.class);
        assertEquals(20,variants);
        Integer mapping=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations WHERE mapping_version=11
                """, Integer.class);
        assertEquals(41,mapping);
        Integer missingPrimary=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='FOREARMS' AND v.active AND NOT EXISTS
                  (SELECT 1 FROM exercise_muscle_activations a
                   WHERE a.exercise_variant_id=v.id AND a.role='PRIMARY')
                """, Integer.class);
        assertEquals(0,missingPrimary);
        Integer defaults=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group='FOREARMS' AND v.active AND v.is_default
                """, Integer.class);
        assertEquals(7,defaults);
        Integer secondsFamilies=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercises
                WHERE code IN ('farmerCarry','deadHang','staticGripHold')
                  AND default_unit='SECONDS' AND calories_estimation_type='DURATION_BASED'
                """, Integer.class);
        assertEquals(3,secondsFamilies);
        Integer deepWithoutSvg=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM muscles WHERE code IN
                ('PRONATOR_TERES','PRONATOR_QUADRATUS','SUPINATOR')
                AND has_svg_region=false AND muscle_group='FOREARMS'
                """,Integer.class);
        assertEquals(3,deepWithoutSvg);
        String pronation=jdbcTemplate.queryForObject("""
                SELECT primary_focus FROM exercise_variants
                WHERE code='forearmPronationDumbbellSeated'
                """,String.class);
        String supination=jdbcTemplate.queryForObject("""
                SELECT primary_focus FROM exercise_variants
                WHERE code='forearmSupinationDumbbellSeated'
                """,String.class);
        assertEquals("FOREARM_PRONATION",pronation);
        assertEquals("FOREARM_SUPINATION",supination);
        String earlierReverseCurl=jdbcTemplate.queryForObject("""
                SELECT e.main_muscle_group FROM exercises e WHERE e.code='reverseCurl'
                """,String.class);
        assertEquals("BICEPS",earlierReverseCurl);
    }


    @Test
    void seedsScapularAndRotatorCuffCatalogV28WithoutFakeSvgMuscles() {
        Integer totalFamilies=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercises
                WHERE main_muscle_group IN ('SCAPULAR','ROTATOR_CUFF') AND active
                """,Integer.class);
        assertEquals(7,totalFamilies);
        Integer totalVariants=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group IN ('SCAPULAR','ROTATOR_CUFF') AND v.active
                """,Integer.class);
        assertEquals(17,totalVariants);
        Integer mapped=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_muscle_activations WHERE mapping_version=12
                """,Integer.class);
        assertEquals(43,mapped);
        Integer defaults=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group IN ('SCAPULAR','ROTATOR_CUFF') AND v.is_default AND v.active
                """,Integer.class);
        assertEquals(7,defaults);
        Integer missingPrimary=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.main_muscle_group IN ('SCAPULAR','ROTATOR_CUFF') AND v.active
                  AND NOT EXISTS (SELECT 1 FROM exercise_muscle_activations a
                                  WHERE a.exercise_variant_id=v.id AND a.role='PRIMARY')
                """,Integer.class);
        assertEquals(0,missingPrimary);
        Integer innerRotatorNoSvg=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM muscles WHERE code='SUBSCAPULARIS'
                AND muscle_group='ROTATOR_CUFF' AND has_svg_region=false
                """,Integer.class);
        assertEquals(1,innerRotatorNoSvg);
        String externalFocus=jdbcTemplate.queryForObject("""
                SELECT primary_focus FROM exercise_variants
                WHERE code='shoulderExternalRotationBandStanding'
                """,String.class);
        String internalFocus=jdbcTemplate.queryForObject("""
                SELECT primary_focus FROM exercise_variants
                WHERE code='shoulderInternalRotationBandStanding'
                """,String.class);
        assertEquals("ROTATOR_CUFF_EXTERNAL_ROTATION",externalFocus);
        assertEquals("ROTATOR_CUFF_INTERNAL_ROTATION",internalFocus);
        Integer existingFacePull=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercises WHERE code='facePull' AND main_muscle_group='SHOULDERS'
                """,Integer.class);
        assertEquals(1,existingFacePull);
    }


    @Test
    void keepsDefaultPronatedMediumPullupAndThreeTricepsFamilies() {
        String defaultPullup=jdbcTemplate.queryForObject("""
                SELECT v.code FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
                WHERE e.code='pullUp' AND v.active AND v.is_default
                """,String.class);
        assertEquals("pullUpBodyweightPronatedMediumGrip",defaultPullup);

        Integer tricepsFamilies=jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exercises e
                WHERE e.code IN ('tricepsPushdown','overheadTricepsExtension','lyingTricepsExtension')
                  AND e.main_muscle_group='TRICEPS' AND e.active
                """,Integer.class);
        assertEquals(3,tricepsFamilies);
    }

    @Test
    void addsManualClassificationFlagWithoutChangingHistoricDays() {
        Integer legacyManual = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM workout_days WHERE day_type_manual IS NULL", Integer.class);
        assertEquals(0, legacyManual);
        Integer column = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name = 'workout_days' AND column_name = 'day_type_manual'
            """, Integer.class);
        assertEquals(1, column);
    }

    @Test
    void classifiesBodyweightFacilitiesAndKeepsWallInsideTheSameFamily() {
        Integer all = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM exercise_variants WHERE equipment='BODYWEIGHT'",Integer.class);
        Integer noEquipment = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants WHERE equipment='BODYWEIGHT'
            AND required_facility IN ('NONE','WALL')""",Integer.class);
        Integer wall = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants WHERE equipment='BODYWEIGHT'
            AND required_facility='WALL'""",Integer.class);
        // V34 adds two bench-supported Copenhagen variations and one floor adduction.
        assertEquals(57,all);
        assertEquals(33,noEquipment);
        assertEquals(4,wall);
        Integer facilityViolations = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants v JOIN exercises e ON e.id=v.exercise_id
            WHERE e.code IN ('pullUp','dip','scapularPullUp','deadHang')
            AND v.required_facility='NONE' AND v.equipment='BODYWEIGHT'""",Integer.class);
        assertEquals(0,facilityViolations);
        String selectedWall = jdbcTemplate.queryForObject("""
            SELECT required_facility FROM exercise_variants WHERE code='scapularPushUpWall'
            """,String.class);
        assertEquals("WALL",selectedWall);
    }
    @Test
    void supportsTimedAndAssistedSetsWithoutBreakingHistoricalRows() {
        Integer metrics=jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name='exercise_set_logs'
              AND column_name IN ('duration_seconds','distance_meters',
                                  'added_weight_kg','assistance_weight_kg','load_mode')
            """,Integer.class);
        assertEquals(5,metrics);
    }
    @Test
    void supportsRepetitionAndTimedWorkoutPlanTargets() {
        Integer nullableReps=jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name='workout_exercises' AND column_name='reps' AND is_nullable='YES'
            """,Integer.class);
        Integer timed=jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.columns
            WHERE table_name='workout_exercises'
            AND column_name IN ('target_duration_seconds','target_distance_meters')
            """,Integer.class);
        assertEquals(1,nullableReps);
        assertEquals(2,timed);
    }
    @Test void createsEnduranceTablesForActivitiesLapsAndSensors() {
        Integer count=jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM information_schema.tables
            WHERE table_name IN ('endurance_activities','endurance_laps','endurance_samples')
            """,Integer.class);
        assertEquals(3,count);
    }
    @Test
    void seedsBodyweightConditioningAndIsometricsV33() {
        Integer variants = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants WHERE code IN (
            'airSquatBodyweight','gluteBridgeBodyweightFloor','wallSitBodyweight',
            'hollowHoldBodyweight','mountainClimberBodyweightAlternating',
            'burpeeBodyweightStandard','jumpingJackBodyweightStandard','pushUpKneesBodyweight')
            """,Integer.class);
        assertEquals(8,variants);
        Integer wall = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants
            WHERE code='wallSitBodyweight'
              AND resistance_source='BODYWEIGHT'
              AND required_facility='WALL'
            """,Integer.class);
        assertEquals(1,wall);
        String unit=jdbcTemplate.queryForObject(
            "SELECT default_unit FROM exercises WHERE code='hollowHold'",String.class);
        assertEquals("SECONDS",unit);
    }

    @Test
    void seedsAdductorFamiliesV34WithoutDuplicatingExistingAdduction() {
        Integer families = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercises
            WHERE main_muscle_group = 'ADDUCTORS'
              AND code IN ('hipAdduction','copenhagenPlank','adductorSqueeze') AND active
            """, Integer.class);
        assertEquals(3, families);

        Integer variants = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants
            WHERE code IN (
                'hipAdductionCableStandingSingleLeg',
                'hipAdductionBandStandingSingleLeg',
                'hipAdductionBodyweightSideLying',
                'copenhagenPlankShortLeverBench',
                'copenhagenPlankLongLeverBench',
                'adductorSqueezeBallSupine',
                'adductorSqueezeBallSeated'
            )
            """, Integer.class);
        assertEquals(7, variants);

        Integer mappings = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_muscle_activations
            WHERE mapping_version = 14
            """, Integer.class);
        assertEquals(14, mappings);

        Integer missingPrimary = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants v
            JOIN exercises e ON e.id = v.exercise_id
            WHERE e.main_muscle_group = 'ADDUCTORS' AND v.active
              AND NOT EXISTS (
                  SELECT 1 FROM exercise_muscle_activations a
                  WHERE a.exercise_variant_id = v.id AND a.role = 'PRIMARY'
              )
            """, Integer.class);
        assertEquals(0, missingPrimary);

        Integer defaults = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants v
            JOIN exercises e ON e.id = v.exercise_id
            WHERE e.main_muscle_group = 'ADDUCTORS' AND v.active AND v.is_default
            """, Integer.class);
        assertEquals(3, defaults);

        Integer duplicateDefaults = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM (
                SELECT e.id FROM exercises e JOIN exercise_variants v ON v.exercise_id = e.id
                WHERE e.main_muscle_group = 'ADDUCTORS' AND v.active AND v.is_default
                GROUP BY e.id HAVING COUNT(*) <> 1
            ) candidates
            """, Integer.class);
        assertEquals(0, duplicateDefaults);

        Integer isoTimers = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercises
            WHERE code IN ('copenhagenPlank','adductorSqueeze')
              AND default_unit = 'SECONDS' AND calories_estimation_type = 'DURATION_BASED'
            """, Integer.class);
        assertEquals(2, isoTimers);

        Integer isometricLoads = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants v
            WHERE v.code IN (
                'copenhagenPlankShortLeverBench','copenhagenPlankLongLeverBench',
                'adductorSqueezeBallSupine','adductorSqueezeBallSeated'
            ) AND v.contraction_type = 'ISOMETRIC'
              AND v.resistance_source = 'BODYWEIGHT'
            """, Integer.class);
        assertEquals(4, isometricLoads);

        Integer copenhagenBenches = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM exercise_variants
            WHERE code IN ('copenhagenPlankShortLeverBench','copenhagenPlankLongLeverBench')
              AND required_facility = 'BENCH'
            """, Integer.class);
        assertEquals(2, copenhagenBenches);

        String originalDefault = jdbcTemplate.queryForObject("""
            SELECT code FROM exercise_variants
            WHERE exercise_id = (SELECT id FROM exercises WHERE code = 'hipAdduction')
              AND is_default = true
            """, String.class);
        assertEquals("hipAdductionMachineSeated", originalDefault);
    }

    @Autowired
    com.gabri.fitcoreapi.workout.repository.WorkoutWeekTemplateRepository weekTemplateRepository;

    private com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate weeklyFixture(String code, int version, int dailyVersion) {
        var active = templateRepository.findByCodeAndVersion("fitcore-beginner-full-body", dailyVersion).orElseThrow();
        var rest = templateRepository.findByCodeAndVersion("fitcore-beginner-rest", dailyVersion).orElseThrow();
        var days = new java.util.ArrayList<com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.DaySelection>();
        for (int i=1; i<=7; i++) days.add(new com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.DaySelection(
                i, i==1 || i==4 ? active : rest, null));
        return new com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate(code, version, "Test week", null,
                com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER,
                java.util.Set.of(com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal.GENERAL_STRENGTH,
                        com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal.GENERAL_FITNESS),
                "Test", "integration test", null, days);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void persistsWeeklyVersionsWithExactDailyReferencesAndNoPlanWrites() {
        int plansBefore = jdbcTemplate.queryForObject("select count(*) from workout_plans", Integer.class);
        int dailyBefore = jdbcTemplate.queryForObject("select count(*) from workout_day_templates", Integer.class);
        var v1 = weekTemplateRepository.saveAndFlush(weeklyFixture("test-week-v53", 1, 1));
        var v2 = weekTemplateRepository.saveAndFlush(weeklyFixture("test-week-v53", 2, 2));
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        templateEntityManager.clear();
        var first = weekTemplateRepository.findByCodeAndVersion("test-week-v53", 1).orElseThrow();
        var second = weekTemplateRepository.findByCodeAndVersion("test-week-v53", 2).orElseThrow();
        assertEquals(7, first.getDays().size());
        assertEquals(java.util.List.of(1,2,3,4,5,6,7), first.getDays().stream().map(
                com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplateDay::getDayIndex).toList());
        assertEquals(2, first.getActiveDayCount());
        assertEquals(2, first.getGoals().size());
        assertEquals(1, first.getDays().getFirst().getDayTemplate().getVersion());
        assertEquals(2, second.getDays().getFirst().getDayTemplate().getVersion());
        assertEquals(first.getDays().getFirst().getDayTemplate().getId(), first.getDays().get(3).getDayTemplate().getId());
        assertEquals(5, first.getDays().stream().filter(com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplateDay::isRest).count());
        assertEquals(12L, second.getDays().getFirst().getDayTemplate().getPlannedPrimarySets());
        assertEquals(7, jdbcTemplate.queryForObject("select count(*) from workout_week_template_days where week_template_id=?", Integer.class, v1.getId()));
        assertEquals(7, jdbcTemplate.queryForObject("select count(*) from workout_week_template_days where week_template_id=?", Integer.class, v2.getId()));
        assertEquals(plansBefore, jdbcTemplate.queryForObject("select count(*) from workout_plans", Integer.class));
        assertEquals(dailyBefore, jdbcTemplate.queryForObject("select count(*) from workout_day_templates", Integer.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void databaseRejectsIncompleteWeekAtDeferredConstraintCheck() {
        jdbcTemplate.update("""
            INSERT INTO workout_week_templates(code,template_version,name,experience_level,eligibility_rationale,
            source_reference,review_status,publication_status,created_at,updated_at)
            VALUES ('incomplete-week-v53',1,'Incomplete','BEGINNER','test','test','UNDER_REVIEW','INTERNAL',now(),now())
            """);
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE"));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void databaseRejectsRestOnlyWeek() {
        var week = weekTemplateRepository.saveAndFlush(weeklyFixture("rest-only-v53",1,2));
        Long rest = templateRepository.findByCodeAndVersion("fitcore-beginner-rest",2).orElseThrow().getId();
        jdbcTemplate.update("update workout_week_template_days set day_template_id=? where week_template_id=?",rest,week.getId());
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE"));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void databaseRejectsDuplicateWeekPosition() {
        var week = weekTemplateRepository.saveAndFlush(weeklyFixture("duplicate-slot-v53",1,2));
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("update workout_week_template_days set day_index=1 where week_template_id=? and day_index=2",week.getId()));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void databaseProtectsReferencedDailyVersion() {
        weekTemplateRepository.saveAndFlush(weeklyFixture("daily-fk-v53",1,1));
        Long rest = templateRepository.findByCodeAndVersion("fitcore-beginner-rest",1).orElseThrow().getId();
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("delete from workout_day_templates where id=?",rest));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void loadsSixInternalWeeklyProgramsWithPinnedSchedulesAndSeparatedDoses() {
        record Expected(String code, String schedule, int activeDays, int resistanceSets, int circuitSets,
                        int mobilitySets, int cardioMin, int cardioMax, int moderateMin, int moderateMax, int goals) {}
        var expected = java.util.List.of(
                new Expected("full-body-2","FULL_BODY REST REST FULL_BODY REST REST REST",2,24,0,0,0,0,0,0,2),
                new Expected("full-body-3","FULL_BODY REST FULL_BODY REST FULL_BODY REST REST",3,36,0,0,0,0,0,0,3),
                new Expected("upper-lower-4","UPPER LOWER REST UPPER LOWER REST REST",4,44,0,0,0,0,0,0,2),
                new Expected("strength-endurance","FULL_BODY CARDIO REST FULL_BODY CARDIO REST REST",4,24,0,0,40,60,20,40,3),
                new Expected("conditioning","CONDITIONING REST CARDIO REST CONDITIONING REST REST",3,0,16,0,20,30,10,20,2),
                new Expected("cardio-mobility","CARDIO MOBILITY CARDIO REST CARDIO MOBILITY REST",5,0,0,8,60,90,30,60,3));
        var all = java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        assertEquals(6, jdbcTemplate.queryForObject("select count(*) from workout_week_templates where code like 'fitcore-beginner-week-%' and template_version=1", Integer.class));
        assertEquals(42, jdbcTemplate.queryForObject("select count(*) from workout_week_template_days d join workout_week_templates w on w.id=d.week_template_id where w.code like 'fitcore-beginner-week-%' and w.template_version=1", Integer.class));
        assertEquals(15, jdbcTemplate.queryForObject("select count(*) from workout_week_template_goals g join workout_week_templates w on w.id=g.week_template_id where w.code like 'fitcore-beginner-week-%' and w.template_version=1", Integer.class));
        for (var e : expected) {
            var week = weekTemplateRepository.findByCodeAndVersion("fitcore-beginner-week-"+e.code(),1).orElseThrow();
            assertEquals(com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.PublicationStatus.INTERNAL,week.getPublicationStatus());
            assertEquals(com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ReviewStatus.UNDER_REVIEW,week.getReviewStatus());
            assertEquals(com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER,week.getExperienceLevel());
            assertEquals(e.activeDays(),week.getActiveDayCount(),e.code());
            assertEquals(e.goals(),week.getGoals().size(),e.code());
            assertEquals(java.util.List.of(1,2,3,4,5,6,7),week.getDays().stream().map(
                    com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplateDay::getDayIndex).toList());
            assertEquals(java.util.List.of(e.schedule().split(" ")),week.getDays().stream()
                    .map(d->d.getDayTemplate().getDayType().name()).toList(),e.code());
            long resistance=0,circuits=0,mobility=0,cardioMin=0,cardioMax=0,moderateMin=0,moderateMax=0;
            for (var slot : week.getDays()) {
                var day = slot.getDayTemplate();
                assertEquals(2,day.getVersion(),e.code());
                var report = com.gabri.fitcoreapi.workout.service.TemplateValidationService.validate(day,all);
                org.junit.jupiter.api.Assertions.assertTrue(report.readyForGeneration(),e.code()+" day "+slot.getDayIndex()+": "+report.issues());
                for (var block : day.getExecutionBlocks()) {
                    if (block.isCircuit()) {
                        circuits += block.circuit().getPlannedStationSets();
                        assertEquals(2,block.circuit().getRounds());
                        assertEquals(4,block.steps().size());
                        continue;
                    }
                    var step = block.steps().getFirst();
                    if (step.isCardio()) {
                        var p = step.cardioBlock().getPrescription();
                        cardioMin+=p.getDurationMinSeconds();
                        cardioMax+=p.getDurationMaxSeconds();
                        if (p.getIntensity()==com.gabri.fitcoreapi.workout.domain.CardioPrescription.Intensity.MODERATE) {
                            moderateMin+=p.getDurationMinSeconds();
                            moderateMax+=p.getDurationMaxSeconds();
                        }
                    } else {
                        var p = step.options().getFirst().getPrescription();
                        if (day.getDayType()==com.gabri.fitcoreapi.workout.domain.WorkoutDayType.MOBILITY) mobility+=p.getSets();
                        else resistance+=p.getSets();
                    }
                }
            }
            assertEquals(e.resistanceSets(),resistance,e.code());
            assertEquals(e.circuitSets(),circuits,e.code());
            assertEquals(e.mobilitySets(),mobility,e.code());
            assertEquals(e.cardioMin()*60L,cardioMin,e.code());
            assertEquals(e.cardioMax()*60L,cardioMax,e.code());
            assertEquals(e.moderateMin()*60L,moderateMin,e.code());
            assertEquals(e.moderateMax()*60L,moderateMax,e.code());
        }
        assertEquals(13,jdbcTemplate.queryForObject("select count(*) from workout_day_templates where code like 'fitcore-beginner-%' and template_version=1",Integer.class));
        assertEquals(13,jdbcTemplate.queryForObject("select count(*) from workout_day_templates where code like 'fitcore-beginner-%' and template_version=2",Integer.class));
    }

    private java.util.List<Integer> blockedWeeklyPositions(String code,
            java.util.Set<com.gabri.fitcoreapi.workout.domain.TemplateCapability> inventory) {
        var week=weekTemplateRepository.findByCodeAndVersion("fitcore-beginner-week-"+code,1).orElseThrow();
        return week.getDays().stream()
                .filter(d->!com.gabri.fitcoreapi.workout.service.TemplateValidationService.validate(d.getDayTemplate(),inventory).readyForGeneration())
                .map(com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplateDay::getDayIndex).toList();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void weeklyCandidatesRespectActualEquipmentWithoutDeletingDays() {
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        assertEquals(java.util.List.of(1,4),blockedWeeklyPositions("full-body-2",home));
        assertEquals(java.util.List.of(1,3,5),blockedWeeklyPositions("full-body-3",home));
        assertEquals(java.util.List.of(1,2,4,5),blockedWeeklyPositions("upper-lower-4",home));
        assertEquals(java.util.List.of(1,2,4,5),blockedWeeklyPositions("strength-endurance",home));
        assertEquals(java.util.List.of(3),blockedWeeklyPositions("conditioning",home));
        home.add(com.gabri.fitcoreapi.workout.domain.TemplateCapability.SAFE_WALKING_SURFACE);
        assertEquals(java.util.List.of(),blockedWeeklyPositions("conditioning",home));
        assertEquals(java.util.List.of(2,6),blockedWeeklyPositions("cardio-mobility",home));
        home.add(com.gabri.fitcoreapi.workout.domain.TemplateCapability.WALL);
        assertEquals(java.util.List.of(),blockedWeeklyPositions("cardio-mobility",home));
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        all.remove(com.gabri.fitcoreapi.workout.domain.TemplateCapability.SAFE_WALKING_SURFACE);
        assertEquals(java.util.List.of(2,5),blockedWeeklyPositions("strength-endurance",all));
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.WeeklyTemplateAnalysisService weeklyAnalysis;

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void analyzesAllSeededWeeksWithRealSelectedCatalogueData() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        record Expected(String suffix,long strength,long circuit,long mobility,long cardioMin,long cardioMax) {}
        var cases=java.util.List.of(new Expected("full-body-2",24,0,0,0,0),
                new Expected("full-body-3",36,0,0,0,0),new Expected("upper-lower-4",44,0,0,0,0),
                new Expected("strength-endurance",24,0,0,2400,3600),new Expected("conditioning",0,16,0,1200,1800),
                new Expected("cardio-mobility",0,0,8,3600,5400));
        int plansBefore=jdbcTemplate.queryForObject("select count(*) from workout_plans",Integer.class);
        for(var e:cases) {
            var result=weeklyAnalysis.analyze("fitcore-beginner-week-"+e.suffix(),1,all);
            var report=result.analysis();
            var s=report.weekly();
            org.junit.jupiter.api.Assertions.assertTrue(s.selectionComplete(),e.suffix());
            assertEquals(7,report.days().size());
            assertEquals(7,result.selections().size());
            assertEquals(report.scheduledActiveDays(),report.includedActiveDays());
            assertEquals(e.strength(),s.conventionalResistanceSets(),e.suffix());
            assertEquals(e.circuit(),s.circuitStationSets(),e.suffix());
            assertEquals(e.mobility(),s.mobilitySets(),e.suffix());
            assertEquals(e.strength()+e.circuit()+e.mobility(),s.totalExerciseSets(),e.suffix());
            assertEquals(0,s.otherExerciseSets(),e.suffix());
            assertEquals(e.cardioMin(),s.cardioSeconds().min(),e.suffix());
            assertEquals(e.cardioMax(),s.cardioSeconds().max(),e.suffix());
            if(e.strength()+e.circuit()>0) {
                org.junit.jupiter.api.Assertions.assertFalse(s.muscles().isEmpty(),e.suffix());
                org.junit.jupiter.api.Assertions.assertFalse(s.mappingVersions().isEmpty(),e.suffix());
            } else org.junit.jupiter.api.Assertions.assertTrue(s.muscles().isEmpty(),e.suffix());
        }
        assertEquals(plansBefore,jdbcTemplate.queryForObject("select count(*) from workout_plans",Integer.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void weeklyAnalysisUsesExactOccurrencePreferencesAndFlagsExcludedDays() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var code="fitcore-beginner-week-full-body-2";
        var result=weeklyAnalysis.analyze(code,1,all,java.util.Map.of(4,java.util.Map.of(5,3)));
        var first=result.selections().get(0).report().resolution().steps().get(4).selected();
        var fourth=result.selections().get(3).report().resolution().steps().get(4).selected();
        assertEquals("seatedCableRowNeutralGrip",first.variantCode());
        assertEquals("oneArmDumbbellRowChestSupportedIncline",fourth.variantCode());
        assertEquals("PER_SIDE",fourth.dose().countingMode());
        assertEquals(24,result.analysis().weekly().totalExerciseSets());
        var base=weeklyAnalysis.analyze(code,1,all).analysis();
        assertEquals(base.weekly().exerciseRepetitions().min()+16,result.analysis().weekly().exerciseRepetitions().min());
        assertEquals(base.weekly().exerciseRepetitions().max()+24,result.analysis().weekly().exerciseRepetitions().max());
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var partial=weeklyAnalysis.analyze("fitcore-beginner-week-conditioning",1,home);
        org.junit.jupiter.api.Assertions.assertFalse(partial.analysis().weekly().selectionComplete());
        assertEquals(3,partial.analysis().scheduledActiveDays());
        assertEquals(2,partial.analysis().includedActiveDays());
        assertEquals(16,partial.analysis().weekly().circuitStationSets());
        assertEquals(0,partial.analysis().weekly().cardioSeconds().max());
        org.junit.jupiter.api.Assertions.assertFalse(partial.analysis().days().get(2).included());
        org.junit.jupiter.api.Assertions.assertFalse(partial.selections().get(2).report().readyForGeneration());
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->weeklyAnalysis.analyze(code,1,all,java.util.Map.of(8,java.util.Map.of(1,1))));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void weeklyRecoveryUsesSelectedOccurrencesAndRealCatalogueExposure() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var r=weeklyAnalysis.analyze("fitcore-beginner-week-full-body-3",1,all).analysis().recovery();
        assertEquals(3,r.resistanceDays());
        assertEquals(3,r.conventionalResistanceDays());
        assertEquals(0,r.circuitDays());
        org.junit.jupiter.api.Assertions.assertTrue(r.selectionComplete());
        org.junit.jupiter.api.Assertions.assertFalse(r.muscleGroups().isEmpty());
        for(var f:r.muscleGroups()) if(!f.substantiveDays().isEmpty()) {
            assertEquals(java.util.List.of(1,3,5),f.substantiveDays(),f.code());
            assertEquals(java.util.List.of(2,2,3),f.observedGaps().stream().map(g->g.calendarDayGap()).toList(),f.code());
            assertEquals(3,f.exposures().size(),f.code());
            for(var e:f.exposures()) if(e.substantive()) {
                assertEquals(3,e.lowestPlannedRir(),f.code());
                assertEquals(0,e.exposureSetsWithoutRir(),f.code());
            }
        }
        org.junit.jupiter.api.Assertions.assertTrue(r.overlaps().isEmpty());
        var hybrid=weeklyAnalysis.analyze("fitcore-beginner-week-strength-endurance",1,all).analysis().recovery();
        assertEquals(2,hybrid.resistanceDays());
        assertEquals(2,hybrid.cardioDays());
        org.junit.jupiter.api.Assertions.assertFalse(hybrid.cardioOverlaps().isEmpty());
        org.junit.jupiter.api.Assertions.assertTrue(hybrid.cardioOverlaps().stream().allMatch(o->o.reviewSuggested()));
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var partial=weeklyAnalysis.analyze("fitcore-beginner-week-conditioning",1,home).analysis().recovery();
        assertEquals(3,partial.scheduledActiveDays());
        assertEquals(2,partial.includedActiveDays());
        assertEquals(2,partial.circuitDays());
        assertEquals(java.util.List.of(3),partial.excludedDays());
        org.junit.jupiter.api.Assertions.assertFalse(partial.selectionComplete());
        org.junit.jupiter.api.Assertions.assertFalse(partial.noDetectedMissingMuscleMappings());
        org.junit.jupiter.api.Assertions.assertTrue(partial.cardioOverlaps().isEmpty());
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService weeklyValidator;

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void weeklyValidationCombinesExactSelectionsTimeAndUserConstraints() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var code="fitcore-beginner-week-strength-endurance";
        var unrestricted=com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Constraints.unrestricted();
        var report=weeklyValidator.validate(code,1,all,java.util.Map.of(),unrestricted);
        org.junit.jupiter.api.Assertions.assertTrue(report.readyForGeneration());
        org.junit.jupiter.api.Assertions.assertFalse(report.approvedForPublication());
        assertEquals(7,report.result().duration().days().size());
        assertEquals(new com.gabri.fitcoreapi.workout.service.WeeklyTrainingAnalysis.Range(1200,1800),
                report.result().duration().days().get(1).estimate().seconds());
        assertEquals(0,report.result().duration().days().get(2).estimate().seconds().max());
        var tight=new com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Constraints(
                java.util.Set.of(1,2,3,4,6,7),java.util.Map.of(2,25,5,19),1,null);
        var constrained=weeklyValidator.validate(code,1,all,java.util.Map.of(),tight);
        org.junit.jupiter.api.Assertions.assertFalse(constrained.readyForGeneration());
        for(var expected:java.util.List.of("DAY_UNAVAILABLE","SESSION_ESTIMATED_MIN_EXCEEDS_BUDGET",
                "SESSION_ESTIMATED_MAX_EXCEEDS_BUDGET","WEEK_ESTIMATED_MIN_EXCEEDS_BUDGET","LOWER_BODY_AND_CARDIO"))
            org.junit.jupiter.api.Assertions.assertTrue(constrained.issues().stream().anyMatch(i->i.code().equals(expected)),expected);
        var alternate=weeklyValidator.validate(code,1,all,java.util.Map.of(4,java.util.Map.of(5,3)),unrestricted);
        assertEquals(report.result().duration().days().getFirst().estimate(),alternate.result().duration().days().getFirst().estimate());
        org.junit.jupiter.api.Assertions.assertTrue(alternate.result().duration().days().get(3).estimate().seconds().min()
                >report.result().duration().days().get(3).estimate().seconds().min());
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE);
        var partial=weeklyValidator.validate("fitcore-beginner-week-conditioning",1,home,java.util.Map.of(),unrestricted);
        org.junit.jupiter.api.Assertions.assertFalse(partial.readyForGeneration());
        org.junit.jupiter.api.Assertions.assertFalse(partial.result().duration().complete());
        org.junit.jupiter.api.Assertions.assertNull(partial.result().duration().days().get(2).estimate());
        assertEquals(2,partial.result().analysis().includedActiveDays());
        org.junit.jupiter.api.Assertions.assertTrue(partial.issues().stream().anyMatch(i->i.code().equals("EQUIPMENT_UNAVAILABLE")&&i.dayIndex()==3));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void allSeededWeeksAreTechnicallyReadyButNotPublishedWithFullEquipment() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        for(String suffix:java.util.List.of("full-body-2","full-body-3","upper-lower-4","strength-endurance","conditioning","cardio-mobility")) {
            var r=weeklyValidator.validate("fitcore-beginner-week-"+suffix,1,all,java.util.Map.of(),
                    com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Constraints.unrestricted());
            org.junit.jupiter.api.Assertions.assertTrue(r.readyForGeneration(),suffix+": "+r.issues());
            org.junit.jupiter.api.Assertions.assertFalse(r.approvedForPublication(),suffix);
            org.junit.jupiter.api.Assertions.assertTrue(r.result().duration().complete(),suffix);
            assertEquals(r.result().duration().includedSeconds().min(),r.result().duration().days().stream()
                    .mapToLong(d->d.estimate().seconds().min()).sum());
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    void auditsEveryWeeklyCandidateAndComparesCoverageImprovements() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var home=java.util.EnumSet.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.STANDING_SPACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.SAFE_WALKING_SURFACE,
                com.gabri.fitcoreapi.workout.domain.TemplateCapability.WALL);
        var constraints=com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Constraints.unrestricted();
        var revised=java.util.Map.of("full-body-2",30L,"full-body-3",45L,"upper-lower-4",48L,"strength-endurance",30L);
        for(String suffix:java.util.List.of("full-body-2","full-body-3","upper-lower-4","strength-endurance","conditioning","cardio-mobility")) {
            String code="fitcore-beginner-week-"+suffix;
            var baseline=weeklyValidator.validate(code,1,all,java.util.Map.of(),constraints);
            auditWeeklyCandidate(suffix,1,baseline,weeklyValidator.validate(code,1,home,java.util.Map.of(),constraints));
            assertEquals(7,baseline.result().duration().days().size());
            if(revised.containsKey(suffix)) {
                var groups=baseline.result().analysis().weekly().muscleGroups();
                for(String group:java.util.List.of("CHEST","HAMSTRINGS"))
                    org.junit.jupiter.api.Assertions.assertTrue(groups.stream().anyMatch(g->g.code().equals(group)&&g.primarySets()>0),
                            suffix+" region group "+group);
                org.junit.jupiter.api.Assertions.assertFalse(baseline.result().analysis().weekly().noDetectedMissingMuscleMappings());
                org.junit.jupiter.api.Assertions.assertTrue(baseline.result().analysis().weekly().mappingIssues().stream()
                        .anyMatch(i->i.code().name().equals("GROUP_ONLY_REGION")));
            }
            org.junit.jupiter.api.Assertions.assertTrue(baseline.readyForGeneration());
            org.junit.jupiter.api.Assertions.assertFalse(baseline.approvedForPublication());
            if(!revised.containsKey(suffix)) continue;
            var candidate=weeklyValidator.validate(code,2,all,java.util.Map.of(),constraints);
            auditWeeklyCandidate(suffix,2,candidate,weeklyValidator.validate(code,2,home,java.util.Map.of(),constraints));
            org.junit.jupiter.api.Assertions.assertTrue(candidate.readyForGeneration(),suffix+": "+candidate.issues());
            org.junit.jupiter.api.Assertions.assertFalse(candidate.approvedForPublication());
            var a=baseline.result().analysis().weekly();var b=candidate.result().analysis().weekly();
            assertEquals(revised.get(suffix).longValue(),b.conventionalResistanceSets());
            assertEquals(a.cardioSeconds(),b.cardioSeconds());
            assertEquals(a.mobilitySets(),b.mobilitySets());
            assertEquals(a.circuitStationSets(),b.circuitStationSets());
            assertEquals(baseline.result().analysis().days().stream().map(d->d.dayType()).toList(),
                    candidate.result().analysis().days().stream().map(d->d.dayType()).toList());
            assertEquals(baseline.result().goals(),candidate.result().goals());
            org.junit.jupiter.api.Assertions.assertTrue(candidate.result().duration().includedSeconds().min()
                    >baseline.result().duration().includedSeconds().min());
            for(String group:suffix.equals("upper-lower-4")?java.util.List.of("SHOULDERS"):
                    java.util.List.of("SHOULDERS","CALVES","CORE")) {
                long before=a.muscleGroups().stream().filter(e->e.code().equals(group)).mapToLong(e->e.primarySets()).sum();
                long after=b.muscleGroups().stream().filter(e->e.code().equals(group)).mapToLong(e->e.primarySets()).sum();
                org.junit.jupiter.api.Assertions.assertTrue(after>before,suffix+" "+group+" primary exposure "+before+" -> "+after);
            }
            // No loss of a previous primary/secondary exposure when only accessories are appended.
            for(var prior:a.muscles()) {
                var current=b.muscles().stream().filter(e->e.code().equals(prior.code())).findFirst().orElseThrow();
                org.junit.jupiter.api.Assertions.assertTrue(current.primarySets()>=prior.primarySets(),prior.code());
                org.junit.jupiter.api.Assertions.assertTrue(current.secondarySets()>=prior.secondarySets(),prior.code());
            }
        }
        assertEquals(6,jdbcTemplate.queryForObject("select count(*) from workout_week_templates where code like 'fitcore-beginner-week-%' and template_version=1",Integer.class));
        assertEquals(4,jdbcTemplate.queryForObject("select count(*) from workout_week_templates where code like 'fitcore-beginner-week-%' and template_version=2",Integer.class));
        assertEquals(13,jdbcTemplate.queryForObject("select count(*) from workout_day_templates where code like 'fitcore-beginner-%' and template_version=2",Integer.class));
    }

    private void auditWeeklyCandidate(String suffix,int version,
            com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Report report,
            com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Report home) {
        var result=report.result();var s=result.analysis().weekly();var r=result.analysis().recovery();
        var groups=s.muscleGroups().stream().map(e->e.code()+":"+e.primarySets()+"/"+e.secondarySets()+"/"+e.estimatedWeightedSets()).toList();
        var muscles=s.muscles().stream().map(e->e.code()+":"+e.primarySets()+"/"+e.secondarySets()+"/"+e.estimatedWeightedSets()).toList();
        var warnings=report.issues().stream().collect(java.util.stream.Collectors.groupingBy(i->i.code(),java.util.TreeMap::new,java.util.stream.Collectors.counting()));
        var gaps=report.issues().stream().filter(i->i.code().equals("NO_OBSERVED_PRIMARY_EXPOSURE")).map(i->i.muscleGroup()).toList();
        var frequency=r.muscleGroups().stream().map(f->f.code()+":"+f.primaryDays()+"/"+f.secondaryOnlyDays()+"/"+f.shortestObservedGapDays()).toList();
        var time=result.duration().days().stream().map(d->d.dayIndex()+":"+d.estimate().seconds().min()+"-"+d.estimate().seconds().max()).toList();
        System.out.println("WEEK_AUDIT "+suffix+" v"+version+" sets="+s.conventionalResistanceSets()+" circuit="+s.circuitStationSets()+" mobility="+s.mobilitySets()
                +" seconds="+result.duration().includedSeconds().min()+"-"+result.duration().includedSeconds().max()+" daySeconds="+time
                +" homeExcluded="+home.result().analysis().recovery().excludedDays()+" mappingVersions="+s.mappingVersions()+" warnings="+warnings+" coverageGaps="+gaps);
        System.out.println("WEEK_GROUPS "+suffix+" v"+version+" "+groups);
        System.out.println("WEEK_MUSCLES "+suffix+" v"+version+" "+muscles);
        System.out.println("WEEK_FREQUENCY "+suffix+" v"+version+" "+frequency);
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.WeeklyProgramCatalogService weeklyCatalog;

    @Test
    @org.springframework.transaction.annotation.Transactional(readOnly=true)
    void weeklyCatalogRequiresExplicitLocalOptInAndPreservesExactVersions() {
        var local=new org.springframework.mock.env.MockEnvironment();
        local.setActiveProfiles("local");
        var prod=new org.springframework.mock.env.MockEnvironment();
        prod.setActiveProfiles("local","prod");
        for(var closed:java.util.List.of(
                new com.gabri.fitcoreapi.workout.service.WeeklyProgramCatalogService(weekTemplateRepository,weeklyValidator,false,local),
                new com.gabri.fitcoreapi.workout.service.WeeklyProgramCatalogService(weekTemplateRepository,weeklyValidator,true,prod))) {
            assertEquals(0,closed.list(null,null,null,null,null).size());
            org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.ResourceNotFoundException.class,
                    ()->closed.detail("fitcore-beginner-week-full-body-2",1));
        }
        var open=new com.gabri.fitcoreapi.workout.service.WeeklyProgramCatalogService(weekTemplateRepository,weeklyValidator,true,local);
        assertEquals(10,open.list(null,null,null,null,null).size());
        assertEquals(6,open.list(null,null,null,1,null).size());
        assertEquals(4,open.list(null,null,null,2,null).size());
        var v1=open.detail("fitcore-beginner-week-full-body-2",1);
        var v2=open.detail("fitcore-beginner-week-full-body-2",2);
        assertEquals(6,v1.days().getFirst().definition().steps().size());
        assertEquals(9,v2.days().getFirst().definition().steps().size());
        assertEquals("fitcore-weekly-full-body-coverage",v2.program().days().getFirst().code());
        org.junit.jupiter.api.Assertions.assertTrue(v2.program().developmentPreview());
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.ResourceNotFoundException.class,
                ()->open.detail("fitcore-beginner-week-conditioning",2));
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.ResourceNotFoundException.class,
                ()->templateCatalog.detail("fitcore-weekly-full-body-coverage",1));
        assertEquals(2,open.list(null,null,java.util.Set.of(1,4),null,null).size());
        assertEquals(0,open.list(null,null,java.util.Set.of(),null,null).size());
        assertEquals(1,open.list(com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal.MOBILITY,null,null,null,"MOVILIDAD").size());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void weeklyRoutesAuthenticateAndPreviewWithoutWritingPlans() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Weekly viewer","viewer-weekly@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other weekly","other-weekly@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);
        templateEntityManager.persist(new com.gabri.fitcoreapi.auth.domain.UserCredential(user,"test-hash",
                com.gabri.fitcoreapi.auth.domain.UserRole.USER));
        templateEntityManager.flush();
        var bearer="Bearer "+templateJwt.generateToken(org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password("test-hash").roles("USER").build());
        var base="/api/users/"+user.getId()+"/workout-week-templates";
        var foreign="/api/users/"+other.getId()+"/workout-week-templates";
        long before=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        long daysBefore=jdbcTemplate.queryForObject("select count(*) from workout_days",Long.class);
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(foreign).header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base).header("Authorization",bearer)
                .param("availableDays","1,4"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.length()").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[0].version").value(1))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$[1].version").value(2));
        String detail=base+"/fitcore-beginner-week-full-body-2/versions/2";
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(detail).header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.program.reviewStatus").value("UNDER_REVIEW"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.days[0].definition.steps.length()").value(9))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.days[0].definition.steps[0].options[0].status").doesNotExist());
        String preview=base+"/fitcore-beginner-week-conditioning/versions/1/preview";
        String inventory="{\"inventory\":[\"FLOOR_SPACE\",\"STANDING_SPACE\",\"SAFE_WALKING_SURFACE\"]}";
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(preview)
                .header("Authorization",bearer).contentType("application/json").content(inventory))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.technicalReady").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.approvedForPublication").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.previewOnly").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.analysis.weekly.circuitStationSets").value(16))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.duration.complete").value(true));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(preview)
                .header("Authorization",bearer).contentType("application/json").content("""
                    {"inventory":["FLOOR_SPACE","STANDING_SPACE"],"availableDays":[1,5],"sessionBudgets":[{"dayIndex":1,"maxMinutes":1}]}
                    """))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.technicalReady").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.duration.complete").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.analysis.recovery.excludedDays[0]").value(3));
        for(String body:java.util.List.of("{}","{bad","{\"inventory\":[\"UNKNOWN\"]}","{\"inventory\":[\"FLOOR_SPACE\",\"FLOOR_SPACE\"]}",
                "{\"inventory\":[],\"availableDays\":[1,1]}","{\"inventory\":[],\"availableDays\":[8]}",
                "{\"inventory\":[],\"sessionBudgets\":[{\"dayIndex\":1,\"maxMinutes\":0}]}",
                "{\"inventory\":[],\"preferences\":[{\"dayIndex\":2,\"stepOrder\":1,\"optionOrder\":1}]}",
                "{\"inventory\":[],\"preferences\":[{\"dayIndex\":1,\"stepOrder\":1,\"optionOrder\":1},{\"dayIndex\":1,\"stepOrder\":1,\"optionOrder\":2}]}")) {
            templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(preview)
                    .header("Authorization",bearer).contentType("application/json").content(body))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        }
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(foreign+"/fitcore-beginner-week-conditioning/versions/1/preview")
                .header("Authorization",bearer).contentType("application/json").content(inventory))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base+"/fitcore-beginner-week-conditioning/versions/2")
                .header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
        assertEquals(before,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
        assertEquals(daysBefore,jdbcTemplate.queryForObject("select count(*) from workout_days",Long.class));
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.WeeklyPlanDraftService weeklyDrafts;

    private com.gabri.fitcoreapi.workout.service.WeeklyPlanDraftService.Selection confirmedWeek(String code,int version,
            java.util.Set<com.gabri.fitcoreapi.workout.domain.TemplateCapability> inventory,
            java.time.LocalDate anchor) {
        var constraints=com.gabri.fitcoreapi.workout.service.WeeklyProgramValidationService.Constraints.unrestricted();
        var preview=weeklyCatalog.preview(code,version,inventory,java.util.Map.of(),constraints);
        var prefs=new java.util.TreeMap<Integer,java.util.Map<Integer,Integer>>();
        for(var d:preview.selections()){
            var choices=new java.util.TreeMap<Integer,Integer>();
            for(var step:d.resolution().steps())if(step.selected()!=null)choices.put(step.order(),step.selected().optionOrder());
            if(!choices.isEmpty())prefs.put(d.dayIndex(),choices);
        }
        return new com.gabri.fitcoreapi.workout.service.WeeklyPlanDraftService.Selection(code,version,inventory,prefs,constraints,anchor);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void weeklyDraftRetainsExactPositionsAndIndependentPrescriptionsWithoutWrites() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var date=java.time.LocalDate.of(2026,12,10);
        long plans=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        long sessions=jdbcTemplate.queryForObject("select count(*) from workout_sessions",Long.class);
        var selection=confirmedWeek("fitcore-beginner-week-strength-endurance",2,all,date);
        var draft=weeklyDrafts.materialize(selection);
        var plan=draft.plan();
        org.junit.jupiter.api.Assertions.assertNull(plan.getId());
        org.junit.jupiter.api.Assertions.assertFalse(plan.isActive());
        assertEquals(2,plan.getSourceWeekTemplateVersion());
        assertEquals(date,plan.getCycleAnchorDate());
        assertEquals(java.util.List.of(1,2,4,5),plan.getWorkoutDays().stream().map(d->d.getWeekPosition()).toList());
        assertEquals(java.util.List.of(1,2,3,4),plan.getWorkoutDays().stream().map(d->d.getDayOrder()).toList());
        assertEquals(9,plan.getWorkoutDays().getFirst().getWorkoutExercises().size());
        assertEquals(3,plan.getWorkoutDays().get(1).getCardioBlocks().size());
        org.junit.jupiter.api.Assertions.assertNotSame(plan.getWorkoutDays().getFirst().getWorkoutExercises().getFirst(),
                plan.getWorkoutDays().get(2).getWorkoutExercises().getFirst());
        assertEquals(4,draft.detail().days().get(2).weekPosition());
        assertEquals(plans,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
        assertEquals(sessions,jdbcTemplate.queryForObject("select count(*) from workout_sessions",Long.class));
        var incomplete=new com.gabri.fitcoreapi.workout.service.WeeklyPlanDraftService.Selection(
                selection.code(),selection.version(),all,java.util.Map.of(),selection.constraints(),date);
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->weeklyDrafts.materialize(incomplete));
        var limited=new com.gabri.fitcoreapi.workout.service.WeeklyPlanDraftService.Selection(
                selection.code(),selection.version(),java.util.Set.of(),selection.preferences(),selection.constraints(),date);
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->weeklyDrafts.materialize(limited));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void weeklySchedulePersistsAndDuplicatesWithoutChangingOriginalPositions() {
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var date=java.time.LocalDate.of(2026,12,10);
        var plan=weeklyDrafts.materialize(confirmedWeek("fitcore-beginner-week-conditioning",1,all,date)).plan();
        var user=new com.gabri.fitcoreapi.user.domain.User("Weekly schedule","weekly-schedule@test.invalid",25,null,null);
        templateEntityManager.persist(user);plan.setUser(user);templateEntityManager.persist(plan);templateEntityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        Long id=plan.getId(),userId=user.getId();templateEntityManager.clear();
        var original=generatedPlanService.getWorkoutPlanById(userId,id);
        assertEquals("fitcore-beginner-week-conditioning",original.getSourceWeekTemplateCode());
        assertEquals(date,original.getCycleAnchorDate());
        assertEquals(java.util.List.of(1,3,5),original.getWorkoutDays().stream().map(d->d.getWeekPosition()).sorted().toList());
        // Simulate the normal deferred constraint mode of a new write transaction.
        jdbcTemplate.execute("SET CONSTRAINTS ALL DEFERRED");
        var duplicate=generatedPlanService.duplicateWorkoutPlan(userId,id,"Copy",date.plusDays(2));
        templateEntityManager.flush();
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        assertEquals(date.plusDays(2),duplicate.getCycleAnchorDate());
        assertEquals(java.util.List.of(1,3,5),duplicate.getWorkoutDays().stream().map(d->d.getWeekPosition()).toList());
        assertEquals(8L,duplicate.getWorkoutDays().getFirst().getPlannedExerciseSets());
        assertEquals(1,duplicate.getWorkoutDays().getFirst().getCircuits().size());
        assertEquals(1,duplicate.getSourceWeekTemplateVersion());
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.reviseWorkoutPlan(userId,duplicate.getId(),"Legacy",null,date.plusDays(3),java.util.List.of()));
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.createWorkoutPlan(userId,"Legacy",null,date.plusDays(3),java.util.List.of()));
        assertEquals(date,original.getCycleAnchorDate());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void databaseRejectsScheduledPlanWithoutPositions() {
        var user=new com.gabri.fitcoreapi.user.domain.User("Incomplete schedule","incomplete-schedule@test.invalid",25,null,null);
        templateEntityManager.persist(user);
        var plan=new com.gabri.fitcoreapi.workout.domain.WorkoutPlan(java.util.UUID.randomUUID(),"Incomplete",null,1,false,
                java.time.LocalDate.of(2026,12,10),null);
        plan.setUser(user);plan.recordWeeklyOrigin("fitcore-beginner-week-conditioning",1,plan.getStartDate());
        templateEntityManager.persist(plan);templateEntityManager.flush();
        org.junit.jupiter.api.Assertions.assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                ()->jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE"));
    }

    @Autowired
    com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService weeklyImports;
    @Autowired
    com.gabri.fitcoreapi.user.repository.UserRepository weeklyUsers;
    @Autowired
    com.gabri.fitcoreapi.workout.repository.WorkoutPlanRepository weeklyPlans;
    @Autowired
    com.fasterxml.jackson.databind.ObjectMapper weeklyJson;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void weeklyImportPreparesWithoutWritesAndAtomicallyReplacesExactActivePlan(){
        var user=new com.gabri.fitcoreapi.user.domain.User("Weekly import","weekly-import@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.flush();
        var date=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var old=generatedPlanService.createWorkoutPlan(user.getId(),"Original",null,date.minusDays(2));
        templateEntityManager.flush();
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var selection=confirmedWeek("fitcore-beginner-week-conditioning",1,all,date);
        var request=new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Request(selection,"My week",null);
        long before=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        long sessions=jdbcTemplate.queryForObject("select count(*) from workout_sessions",Long.class);
        var prepared=weeklyImports.prepare(user.getId(),request);
        assertEquals(prepared.confirmationFingerprint(),weeklyImports.prepare(user.getId(),request).confirmationFingerprint());
        assertEquals(old.getId(),prepared.activePlan().id());
        org.junit.jupiter.api.Assertions.assertTrue(prepared.replacesActivePlan());
        org.junit.jupiter.api.Assertions.assertTrue(prepared.internalCandidate());
        org.junit.jupiter.api.Assertions.assertFalse(prepared.draft().active());
        assertEquals(before,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
        var result=weeklyImports.confirm(user.getId(),new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(
                request,prepared.confirmationFingerprint(),old.getId(),true,true,true));
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        assertEquals(before+1,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
        assertEquals(sessions,jdbcTemplate.queryForObject("select count(*) from workout_sessions",Long.class));
        assertEquals(old.getPlanGroupId(),result.planGroupId());
        assertEquals(2,result.version());
        assertEquals("My week",result.name());
        assertEquals(java.util.List.of(1,3,5),result.days().stream().map(d->d.weekPosition()).toList());
        assertEquals(8,result.days().getFirst().plannedExerciseSets());
        assertEquals(3,result.days().get(1).cardioBlocks().size());
        assertEquals(date.minusDays(1),old.getEndDate());
        org.junit.jupiter.api.Assertions.assertFalse(old.isActive());
        assertEquals(result.id(),generatedPlanService.getActiveWorkoutPlan(user.getId()).getId());
        assertEquals(old.getId(),generatedPlanService.getActiveWorkoutPlan(user.getId()).getPreviousPlan().getId());
        // Replay cannot create another revision; expected active id and fingerprint no longer match.
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->weeklyImports.confirm(user.getId(),new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(
                request,prepared.confirmationFingerprint(),old.getId(),true,true,true)));
        assertEquals(before+1,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void weeklyImportRejectsMissingAcknowledgementAndStaleOrAlteredDraft(){
        var user=new com.gabri.fitcoreapi.user.domain.User("Weekly import guard","weekly-guard@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.flush();
        var date=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var selection=confirmedWeek("fitcore-beginner-week-full-body-2",2,all,date);
        var request=new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Request(selection,"My week",null);
        var prepared=weeklyImports.prepare(user.getId(),request);
        org.junit.jupiter.api.Assertions.assertNull(prepared.activePlan());
        org.junit.jupiter.api.Assertions.assertTrue(prepared.warningsRequireAcknowledgement());
        var changed=new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Request(selection,"Changed",null);
        for(var confirmation:java.util.List.of(
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(request,prepared.confirmationFingerprint(),null,false,true,true),
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(request,prepared.confirmationFingerprint(),null,true,false,true),
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(request,prepared.confirmationFingerprint(),null,true,true,false),
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(changed,prepared.confirmationFingerprint(),null,true,true,true),
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(request,prepared.confirmationFingerprint(),99L,true,true,true))){
            org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                    ()->weeklyImports.confirm(user.getId(),confirmation));
        }
        org.junit.jupiter.api.Assertions.assertTrue(weeklyPlans.findByUserAndActiveTrue(user).isEmpty());
        var local=new org.springframework.mock.env.MockEnvironment();local.setActiveProfiles("local");
        var prod=new org.springframework.mock.env.MockEnvironment();prod.setActiveProfiles("local","prod");
        for(var denied:java.util.List.of(
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService(weeklyDrafts,weeklyUsers,weeklyPlans,weeklyJson,false,local),
                new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService(weeklyDrafts,weeklyUsers,weeklyPlans,weeklyJson,true,prod))){
            org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                    ()->denied.prepare(user.getId(),request));
        }
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void weeklyImportRoutesRequireOwnershipAndExplicitConfirmation() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Weekly API import","weekly-api-import@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other import","weekly-api-other@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);
        templateEntityManager.persist(new com.gabri.fitcoreapi.auth.domain.UserCredential(user,"test-hash",
                com.gabri.fitcoreapi.auth.domain.UserRole.USER));
        templateEntityManager.flush();
        var bearer="Bearer "+templateJwt.generateToken(org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password("test-hash").roles("USER").build());
        var route="/api/users/"+user.getId()+"/workout-week-templates/fitcore-beginner-week-conditioning/versions/1";
        var foreign=route.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/");
        var date=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var inventory=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var selection=confirmedWeek("fitcore-beginner-week-conditioning",1,inventory,date);
        var preferences=new java.util.ArrayList<java.util.Map<String,Integer>>();
        selection.preferences().forEach((day,steps)->steps.forEach((step,option)->preferences.add(java.util.Map.of(
                "dayIndex",day,"stepOrder",step,"optionOrder",option))));
        var draft=java.util.Map.of("name","API week","anchorDate",date.toString(),"selection",java.util.Map.of(
                "inventory",inventory.stream().map(Enum::name).toList(),"preferences",preferences));
        String body=weeklyJson.writeValueAsString(draft);
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(foreign+"/prepare-import")
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        var response=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route+"/prepare-import")
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.days.length()").value(3))
                .andReturn().getResponse().getContentAsString();
        String fingerprint=weeklyJson.readTree(response).get("confirmationFingerprint").asText();
        String confirm=weeklyJson.writeValueAsString(java.util.Map.of("draft",draft,"confirmationFingerprint",fingerprint,
                "confirmActivation",true,"acknowledgeWarnings",true,"acknowledgeInternalCandidate",true));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route+"/confirm-import")
                .header("Authorization",bearer).contentType("application/json").content(confirm))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isCreated())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.active").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.days[1].weekPosition").value(3))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.sourceWeekTemplateVersion").value(1));
        jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        assertEquals(1,weeklyPlans.findByUserAndActiveTrue(user).orElseThrow().getVersion());
        org.junit.jupiter.api.Assertions.assertTrue(weeklyPlans.findByUserAndActiveTrue(other).isEmpty());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void customWeeklyRevisionRetainsOriginAndAnchorAndValidatesPositions() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Weekly editing","weekly-edit@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.flush();
        var date=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var selection=confirmedWeek("fitcore-beginner-week-conditioning",1,all,date.minusDays(1));
        var request=new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Request(selection,"Initial",null);
        var prepared=weeklyImports.prepare(user.getId(),request);
        var original=weeklyImports.confirm(user.getId(),new com.gabri.fitcoreapi.workout.service.WeeklyPlanImportService.Confirmation(
                request,prepared.confirmationFingerprint(),null,true,true,true));
        var rows=new java.util.ArrayList<com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest>();
        for(var d:original.days()){
            var obj=(com.fasterxml.jackson.databind.node.ObjectNode)weeklyJson.valueToTree(d);
            obj.put("sourceDayId",d.id());obj.put("preservesTemplateMetadata",true);
            obj.put("weekPosition",d.weekPosition()==3?4:d.weekPosition());
            rows.add(weeklyJson.treeToValue(obj,com.gabri.fitcoreapi.workout.dto.CreateWorkoutDayRequest.class));
        }
        org.junit.jupiter.api.Assertions.assertThrows(com.gabri.fitcoreapi.common.exception.BusinessRuleException.class,
                ()->generatedPlanService.reviseWorkoutPlan(user.getId(),original.id(),"Legacy",null,date,rows));
        var revision=generatedPlanService.reviseWeeklyWorkoutPlan(user.getId(),original.id(),"Customized",null,date,rows);
        templateEntityManager.flush();jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");
        assertEquals(2,revision.getVersion());
        assertEquals(date.minusDays(1),revision.getCycleAnchorDate());
        assertEquals(original.sourceWeekTemplateCode(),revision.getSourceWeekTemplateCode());
        assertEquals(java.util.List.of(1,4,5),revision.getWorkoutDays().stream().map(d->d.getWeekPosition()).toList());
        assertEquals(1,revision.getWorkoutDays().getFirst().getCircuits().size());
        assertEquals(3,revision.getWorkoutDays().get(1).getCardioBlocks().size());
        assertEquals(java.util.List.of(1,3,5),generatedPlanService.getWorkoutPlanById(user.getId(),original.id()).getWorkoutDays().stream().map(d->d.getWeekPosition()).toList());
    }

    @Autowired
    com.gabri.fitcoreapi.workout.personalization.TrainingProfileService trainingProfiles;

    @Test
    @org.springframework.transaction.annotation.Transactional
    void trainingProfileVersionsPreserveUnknownAndConfirmedCollections() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Training profile","training-profile@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other profile","other-profile@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);
        templateEntityManager.persist(new com.gabri.fitcoreapi.auth.domain.UserCredential(user,"test-hash",
                com.gabri.fitcoreapi.auth.domain.UserRole.USER));
        templateEntityManager.flush();
        long uid=user.getId(),otherId=other.getId();
        var bearer="Bearer "+templateJwt.generateToken(org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password("test-hash").roles("USER").build());
        var base="/api/users/"+uid+"/training-profiles";
        var foreign="/api/users/"+otherId+"/training-profiles";
        long plans=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        long goals=jdbcTemplate.queryForObject("select count(*) from goal_profiles",Long.class);
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base+"/active"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(base+"/active").header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isNotFound());
        var first="{\"expectedVersion\":0,\"profile\":{}}";
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(base+"/active")
                .header("Authorization",bearer).contentType("application/json").content(first))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.version").value(1));
        var second="""
                {"expectedVersion":1,"profile":{"experience":"ADVANCED","guidance":"GUIDED","scope":"NOT_ANSWERED",
                  "availability":{"positions":[1,4],"budgets":[{"position":1,"minutes":45}],"weeklyMinutes":90},
                  "inventory":[],"excludedVariantCodes":["chestPressMachinePronatedMediumGrip"]}}
                """;
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(base+"/active")
                .header("Authorization",bearer).contentType("application/json").content(second))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.version").value(2));
        templateEntityManager.flush();jdbcTemplate.execute("SET CONSTRAINTS ALL IMMEDIATE");templateEntityManager.clear();
        var previous=trainingProfiles.version(uid,1).profile();var current=trainingProfiles.current(uid).profile();
        org.junit.jupiter.api.Assertions.assertNull(previous.inventory());
        org.junit.jupiter.api.Assertions.assertNull(previous.availability());
        assertEquals(java.util.Set.of(),current.inventory());
        assertEquals(java.util.Set.of(1,4),current.availability().positions());
        assertEquals(java.util.Map.of(1,45),current.availability().minutesByPosition());
        assertEquals(java.util.Set.of("chestPressMachinePronatedMediumGrip"),current.excludedVariantCodes());
        assertEquals(2,trainingProfiles.history(uid).size());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(base+"/active")
                .header("Authorization",bearer).contentType("application/json").content(second.replace("expectedVersion\":1","expectedVersion\":2")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.version").value(2));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(base+"/active")
                .header("Authorization",bearer).contentType("application/json").content(first))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(foreign+"/versions/1").header("Authorization",bearer))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(foreign+"/active")
                .header("Authorization",bearer).contentType("application/json").content(first))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        for(String invalid:java.util.List.of("{bad","{\"expectedVersion\":2,\"profile\":{\"experience\":\"UNKNOWN\"}}",
                "{\"expectedVersion\":2,\"profile\":{\"excludedVariantCodes\":[\"unknown_variant\"]}}",
                "{\"expectedVersion\":2,\"profile\":{\"availability\":{\"positions\":[1,1]}}}")){
            templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(base+"/active")
                    .header("Authorization",bearer).contentType("application/json").content(invalid))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        }
        assertEquals(2,trainingProfiles.history(uid).size());
        assertEquals(0,trainingProfiles.history(otherId).size());
        assertEquals(plans,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
        assertEquals(goals,jdbcTemplate.queryForObject("select count(*) from goal_profiles",Long.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void personalPlanningContextUsesOwnedCurrentVersionsAndDatedProgressWithoutWrites() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Planning context","planning-context@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other context","other-context@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);
        templateEntityManager.persist(new com.gabri.fitcoreapi.auth.domain.UserCredential(user,"test-hash",
                com.gabri.fitcoreapi.auth.domain.UserRole.USER));
        templateEntityManager.flush();
        var date=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var bearer="Bearer "+templateJwt.generateToken(org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password("test-hash").roles("USER").build());
        var route="/api/users/"+user.getId()+"/personal-planning/assess-context";
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForCandidateSelection").value(false));
        var profile=new com.gabri.fitcoreapi.workout.personalization.TrainingProfile.Snapshot(
                com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.INTERMEDIATE,
                com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.GuidancePreference.GUIDED,
                com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,
                new com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.Availability(java.util.Set.of(1,3,5),
                java.util.Map.of(1,45,3,45,5,45),120),
                java.util.Set.of(com.gabri.fitcoreapi.workout.domain.TemplateCapability.FLOOR_SPACE),java.util.Set.of());
        trainingProfiles.save(user.getId(),0,profile);
        var goal=new com.gabri.fitcoreapi.goal.domain.GoalProfile(com.gabri.fitcoreapi.goal.domain.GoalType.MUSCLE_GAIN,
                null,null,null,null,null,1,true,date.minusDays(2),null,new java.math.BigDecimal("90"),null,
                new java.math.BigDecimal("40"),date.plusDays(28),3,java.util.List.of());
        goal.setUser(user);templateEntityManager.persist(goal);
        var record=new com.gabri.fitcoreapi.progress.domain.ProgressRecord(new java.math.BigDecimal("88"),null,
                null,date.minusDays(1),null);record.setUser(user);templateEntityManager.persist(record);
        var older=new com.gabri.fitcoreapi.progress.domain.ProgressRecord(null,null,new java.math.BigDecimal("39"),date.minusDays(3),null);
        older.setUser(user);templateEntityManager.persist(older);
        var future=new com.gabri.fitcoreapi.progress.domain.ProgressRecord(new java.math.BigDecimal("99"),null,
                null,date.plusDays(1),null);future.setUser(user);templateEntityManager.persist(future);
        templateEntityManager.flush();
        long plans=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        long goals=jdbcTemplate.queryForObject("select count(*) from goal_profiles",Long.class);
        long profiles=jdbcTemplate.queryForObject("select count(*) from training_profiles",Long.class);
        String body=weeklyJson.writeValueAsString(java.util.Map.of("trainingFocus","HYPERTROPHY","expectedTrainingProfileVersion",1,
                "expectedGoalId",goal.getId(),"expectedGoalVersion",1,"confirmNoMusclePriorities",true));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForCandidateSelection").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canGenerate").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.alignment.outcomeFeasibilityEstablished").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.alignment.metrics[0].baseline.value").value(88))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.alignment.metrics[1].baseline.value").value(39))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.alignment.capacity.maximumBudgetForRequestedSessionsMinutes").value(120));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content("{\"trainingFocus\":\"HYPERTROPHY\"}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForCandidateSelection").value(false));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content("{\"expectedTrainingProfileVersion\":0}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isUnauthorized());
        assertEquals(plans,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
        assertEquals(goals,jdbcTemplate.queryForObject("select count(*) from goal_profiles",Long.class));
        assertEquals(profiles,jdbcTemplate.queryForObject("select count(*) from training_profiles",Long.class));
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void personalizedCandidatePoolUsesActualAuditedCatalogueAndOwnerConstraints() throws Exception {
        var user=new com.gabri.fitcoreapi.user.domain.User("Candidate selection","candidate-selection@test.invalid",25,null,null);
        var other=new com.gabri.fitcoreapi.user.domain.User("Other candidate","candidate-other@test.invalid",25,null,null);
        templateEntityManager.persist(user);templateEntityManager.persist(other);
        templateEntityManager.persist(new com.gabri.fitcoreapi.auth.domain.UserCredential(user,"test-hash",
                com.gabri.fitcoreapi.auth.domain.UserRole.USER));templateEntityManager.flush();
        var date=java.time.LocalDate.now(java.time.ZoneOffset.UTC);
        var all=java.util.EnumSet.allOf(com.gabri.fitcoreapi.workout.domain.TemplateCapability.class);
        var profile=new com.gabri.fitcoreapi.workout.personalization.TrainingProfile.Snapshot(
                com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.BEGINNER,
                com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.GuidancePreference.GUIDED,
                com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.ScopeDeclaration.NO_KNOWN_RESTRICTIONS_DECLARED,
                new com.gabri.fitcoreapi.workout.personalization.PersonalPlanningContext.Availability(java.util.Set.of(1,4),
                    java.util.Map.of(1,45,4,45),90),all,java.util.Set.of("chestPressMachinePronatedMediumGrip"));
        trainingProfiles.save(user.getId(),0,profile);
        var goal=new com.gabri.fitcoreapi.goal.domain.GoalProfile(com.gabri.fitcoreapi.goal.domain.GoalType.MUSCLE_GAIN,
                null,null,null,null,null,1,true,date,null,null,null,null,null,2,
                java.util.List.of(com.gabri.fitcoreapi.muscle.domain.MuscleGroup.CHEST));
        goal.setUser(user);templateEntityManager.persist(goal);templateEntityManager.flush();
        var route="/api/users/"+user.getId()+"/personal-planning/exercise-candidates";
        var bearer="Bearer "+templateJwt.generateToken(org.springframework.security.core.userdetails.User.withUsername(user.getEmail())
                .password("test-hash").roles("USER").build());
        var body="{\"trainingFocus\":\"HYPERTROPHY\"}";
        long before=jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class);
        var response=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.selection.auditedVariants").value(com.gabri.fitcoreapi.workout.personalization.PersonalCandidateRequirements.reviewedCodes().size()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canGenerate").value(false))
                .andReturn().getResponse().getContentAsString();
        var candidateResult=weeklyJson.readTree(response);
        assertEquals(0,candidateResult.get("reviewedCodesAbsentFromActiveCatalogue").size());
        assertEquals(7,candidateResult.get("cardio").get("candidates").size());
        org.junit.jupiter.api.Assertions.assertFalse(candidateResult.get("cardio").get("exclusionsConfirmed").asBoolean());
        org.junit.jupiter.api.Assertions.assertFalse(candidateResult.get("coverage").get("doseCoverageEstablished").asBoolean());
        var selection=candidateResult.get("selection");
        org.junit.jupiter.api.Assertions.assertTrue(selection.get("unauditedVariants").asInt()>0);
        org.junit.jupiter.api.Assertions.assertTrue(selection.get("eligibleVariants").asInt()>0);
        for(var c:selection.get("rankedCandidates")){
            var code=c.get("code").asText();
            org.junit.jupiter.api.Assertions.assertTrue(com.gabri.fitcoreapi.workout.personalization.PersonalCandidateRequirements.forVariant(code).isPresent());
            org.junit.jupiter.api.Assertions.assertNotEquals("chestPressMachinePronatedMediumGrip",code);
            assertEquals(0,c.get("missing").size());
        }
        org.junit.jupiter.api.Assertions.assertTrue(java.util.stream.StreamSupport.stream(selection.get("reviewedNonEligible").spliterator(),false)
                .anyMatch(c->c.get("code").asText().equals("chestPressMachinePronatedMediumGrip")&&c.get("reasons").toString().contains("USER_EXCLUDED")));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.selection").doesNotExist());
        // Explicit modality exclusions are independent of variant exclusions.
        var volumeRoute=route.replace("/exercise-candidates","/volume-targets");
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(volumeRoute)
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.volume.budget.weeklyCeiling").value(12))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.volume.history.status").value("UNKNOWN"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.volume.history.weeks.length()").value(4))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.volume.allocationEstablished").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(volumeRoute.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(volumeRoute)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.volume").doesNotExist());
        var prescriptionRoute=route.replace("/exercise-candidates","/prescription-options");
        var optionsResponse=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(prescriptionRoute)
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.prescriptions.allocationEstablished").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false))
                .andReturn().getResponse().getContentAsString();
        var prescriptions=weeklyJson.readTree(optionsResponse).get("prescriptions");
        org.junit.jupiter.api.Assertions.assertTrue(prescriptions.get("availableOptions").asInt()>0);
        for(var option:prescriptions.get("options")){
            org.junit.jupiter.api.Assertions.assertNotEquals("chestPressMachinePronatedMediumGrip",option.get("variantCode").asText());
            org.junit.jupiter.api.Assertions.assertTrue(option.get("targetLoadKg").isNull());
            if(option.get("status").asText().equals("OPTION_AVAILABLE")){
                org.junit.jupiter.api.Assertions.assertTrue(option.get("sets").get("max").asInt()<=2);
                if(option.get("unit").asText().equals("SECONDS"))org.junit.jupiter.api.Assertions.assertTrue(option.get("rirMin").isNull());
                else org.junit.jupiter.api.Assertions.assertTrue(option.get("rirMin").asInt()>0);
            }
        }
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(prescriptionRoute.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(prescriptionRoute)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.prescriptions").doesNotExist());
        var structureRoute=route.replace("/exercise-candidates","/weekly-structures");
        var structureResponse=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(structureRoute)
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.structures.allocationEstablished").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.structures.recoveryEstablished").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false))
                .andReturn().getResponse().getContentAsString();
        var structures=weeklyJson.readTree(structureResponse).get("structures");
        assertEquals(2,structures.get("comparisons").size());
        for(var comparison:structures.get("comparisons")){
            assertEquals(7,comparison.get("slots").size());
            for(var slot:comparison.get("slots")){
                if(!slot.get("dayType").asText().equals("REST"))
                    org.junit.jupiter.api.Assertions.assertTrue(java.util.Set.of(1,4).contains(slot.get("position").asInt()));
                for(var code:slot.get("allowedVariantCodes"))
                    org.junit.jupiter.api.Assertions.assertNotEquals("chestPressMachinePronatedMediumGrip",code.asText());
            }
        }
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(structureRoute.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(body))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(structureRoute)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.structures").doesNotExist());
        var cardioBody="{\"trainingFocus\":\"AEROBIC_ENDURANCE\",\"cardioExcludedModalities\":[\"WALK\"]}";
        var cardioResponse=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(route)
                .header("Authorization",bearer).contentType("application/json").content(cardioBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andReturn().getResponse().getContentAsString();
        var cardio=weeklyJson.readTree(cardioResponse).get("cardio");
        org.junit.jupiter.api.Assertions.assertTrue(cardio.get("exclusionsConfirmed").asBoolean());
        assertEquals("BLOCKED",cardio.get("candidates").get(0).get("status").asText());
        org.junit.jupiter.api.Assertions.assertTrue(cardio.get("mainCardioCandidateAvailable").asBoolean());
        var modalityRoute=route.replace("/exercise-candidates","/cardio-mobility-options");
        var modalityResponse=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(modalityRoute)
                .header("Authorization",bearer).contentType("application/json").content(cardioBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.modalities.cardio.length()").value(1))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.modalities.cardio[0].modality").value("STATIONARY_BIKE"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.modalities.cardio[0].blocks.length()").value(3))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.mixedStructures.comparisons[0].family").value("AEROBIC_ONLY"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.mixedStructures.comparisons[0].cardioDays").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false))
                .andReturn().getResponse().getContentAsString();
        var mobilityOptions=weeklyJson.readTree(modalityResponse).get("modalities").get("mobility");
        assertEquals(4,mobilityOptions.size());
        for(var option:mobilityOptions)org.junit.jupiter.api.Assertions.assertTrue(option.get("focusEvidenceLimited").asBoolean());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(modalityRoute.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(cardioBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(modalityRoute)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.modalities").doesNotExist());
        var timeRoute=route.replace("/exercise-candidates","/time-fit");
        var timeBody=weeklyJson.writeValueAsString(java.util.Map.of("context",weeklyJson.readTree(cardioBody),"family","AEROBIC_ONLY",
                "days",java.util.List.of(java.util.Map.of("position",1,"resistance",java.util.List.of(),"mobility",java.util.List.of(),"cardio","STATIONARY_BIKE"),
                        java.util.Map.of("position",4,"resistance",java.util.List.of(),"mobility",java.util.List.of(),"cardio","STATIONARY_BIKE"))));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(timeRoute)
                .header("Authorization",bearer).contentType("application/json").content(timeBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.timeFit.weeklySeconds.min").value(2400))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.timeFit.weeklySeconds.max").value(3000))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.timeFit.days.length()").value(2))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.timeFit.withinEstimatedLimits").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.timeFit.fullPlanValidated").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false));
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(timeRoute)
                .header("Authorization",bearer).contentType("application/json").content(timeBody.replace("STATIONARY_BIKE","WALK")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(timeRoute.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(timeBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        var prepareRoute=route.replace("/exercise-candidates","/prepare-generation");
        var previewRoute=route.replace("/exercise-candidates","/preview-proposal");
        var preparedResponse=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(prepareRoute)
                .header("Authorization",bearer).contentType("application/json").content(cardioBody))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForExplicitDraft").value(true))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.automaticAllocationAvailable").value(false))
                .andReturn().getResponse().getContentAsString();
        var prepared=weeklyJson.readTree(preparedResponse);
        var fingerprint=prepared.get("provenance").get("inputFingerprint").asText();
        org.junit.jupiter.api.Assertions.assertTrue(fingerprint.matches("[0-9a-f]{64}"));
        var previewBody=(com.fasterxml.jackson.databind.node.ObjectNode)weeklyJson.readTree(timeBody);
        previewBody.put("expectedInputFingerprint",fingerprint);
        var previewResponse=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(previewRoute)
                .header("Authorization",bearer).contentType("application/json").content(previewBody.toString()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.origin").value("EXPLICIT_SELECTION"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.state").value("DRAFT_REQUIRES_VALIDATION"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.days.length()").value(7))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.days[0].cardio[0].phase").value("WARM_UP"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.days[0].cardio[1].minSeconds").value(600))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.days[1].dayType").value("REST"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.fullPlanValidated").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.draft.canActivate").value(false))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.canSave").value(false))
                .andReturn().getResponse().getContentAsString();
        var repeat=templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(previewRoute)
                .header("Authorization",bearer).contentType("application/json").content(previewBody.toString()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk()).andReturn().getResponse().getContentAsString();
        assertEquals(weeklyJson.readTree(previewResponse),weeklyJson.readTree(repeat));
        var changed=previewBody.deepCopy();
        ((com.fasterxml.jackson.databind.node.ObjectNode)changed.get("context")).putArray("cardioExcludedModalities");
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(previewRoute)
                .header("Authorization",bearer).contentType("application/json").content(changed.toString()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isBadRequest());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(previewRoute.replace("/users/"+user.getId()+"/","/users/"+other.getId()+"/"))
                .header("Authorization",bearer).contentType("application/json").content(previewBody.toString()))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());
        templateMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(prepareRoute)
                .header("Authorization",bearer).contentType("application/json").content("{}"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.readyForExplicitDraft").value(false));
        assertEquals(before,jdbcTemplate.queryForObject("select count(*) from workout_plans",Long.class));
    }
}
