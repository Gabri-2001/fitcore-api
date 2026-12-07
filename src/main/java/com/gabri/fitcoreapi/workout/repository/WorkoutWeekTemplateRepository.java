package com.gabri.fitcoreapi.workout.repository;

import com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface WorkoutWeekTemplateRepository extends JpaRepository<WorkoutWeekTemplate, Long> {
    java.util.List<WorkoutWeekTemplate> findByCodeIn(java.util.Collection<String> codes);
    Optional<WorkoutWeekTemplate> findByCodeAndVersion(String code, int version);
}
