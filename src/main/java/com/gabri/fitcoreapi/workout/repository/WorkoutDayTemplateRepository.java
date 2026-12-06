package com.gabri.fitcoreapi.workout.repository;

import com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate;
import com.gabri.fitcoreapi.workout.domain.WorkoutDayType;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface WorkoutDayTemplateRepository extends JpaRepository<WorkoutDayTemplate, Long> {
    List<WorkoutDayTemplate> findByCodeInAndVersionOrderByCodeAsc(java.util.Collection<String> codes,int version);
    Optional<WorkoutDayTemplate> findByCodeAndVersion(String code, int version);
    List<WorkoutDayTemplate> findByDayTypeAndExperienceLevelOrderByCodeAscVersionDesc(
            WorkoutDayType dayType, WorkoutDayTemplate.ExperienceLevel experienceLevel);
}
