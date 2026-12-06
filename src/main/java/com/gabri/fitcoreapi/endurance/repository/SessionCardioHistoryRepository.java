package com.gabri.fitcoreapi.endurance.repository;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionCardioBlock;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionStatus;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

/** Read-only projection; no copying, deleting or updating workout results from endurance. */
public interface SessionCardioHistoryRepository extends Repository<WorkoutSessionCardioBlock,Long> {
    @Query("select b from WorkoutSessionCardioBlock b join fetch b.workoutSession s where s.user.id = :userId and s.status = :sessionStatus and b.status = :blockStatus")
    List<WorkoutSessionCardioBlock> findCompleted(@Param("userId") Long userId,
        @Param("sessionStatus") WorkoutSessionStatus sessionStatus,
        @Param("blockStatus") WorkoutSessionCardioBlock.Status blockStatus);
}
