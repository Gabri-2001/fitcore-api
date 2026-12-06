package com.gabri.fitcoreapi.workout.personalization;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TrainingProfileRepository extends JpaRepository<TrainingProfile,Long> {
    Optional<TrainingProfile> findFirstByUserIdOrderByVersionDesc(Long userId);
    Optional<TrainingProfile> findByUserIdAndVersion(Long userId,int version);
    List<TrainingProfile> findByUserIdOrderByVersionDesc(Long userId);
}
