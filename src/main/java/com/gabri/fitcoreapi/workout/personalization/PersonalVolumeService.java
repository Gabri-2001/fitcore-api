package com.gabri.fitcoreapi.workout.personalization;

import com.gabri.fitcoreapi.exercise.domain.ExerciseCategory;
import com.gabri.fitcoreapi.workout.domain.ExerciseSetLog;
import com.gabri.fitcoreapi.workout.repository.ExerciseSetLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import java.time.LocalDate;
import java.util.*;

@Service
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
public class PersonalVolumeService {
    private final PersonalExerciseSelectionService candidates;
    private final ExerciseSetLogRepository logs;
    public PersonalVolumeService(PersonalExerciseSelectionService candidates,ExerciseSetLogRepository logs){
        this.candidates=candidates;this.logs=logs;
    }
    public record Result(PersonalExerciseSelectionService.Result candidates,PersonalVolumePolicy.Report volume,
                         boolean canGenerate,boolean canSave){}
    public Result inspect(Long userId,PersonalPlanningContextService.Request request){
        var pool=candidates.inspect(userId,request);
        if(pool.selection()==null)return new Result(pool,null,false,false);
        var context=pool.assessment().context();var end=context.evaluatedOn();
        var from=end.minusWeeks(PersonalVolumePolicy.HISTORY_WEEKS);
        var observed=observations(logs.findCompletedForStatistics(userId,from,end.minusDays(1)),from,end);
        return new Result(pool,PersonalVolumePolicy.inspect(context,pool.selection(),
                PersonalVolumePolicy.History.endingBefore(end,observed)),false,false);
    }
    /** Only actual, completed, positive work in finalized sessions; no planned or aggregate performedSets fallback. */
    static Map<LocalDate,Long> observations(List<ExerciseSetLog> rows,LocalDate from,LocalDate endExclusive){
        var totals=new TreeMap<LocalDate,Long>();var seen=new HashSet<Long>();
        for(var row:rows){
            var exercise=row.getWorkoutSessionExercise();var session=exercise.getWorkoutSession();
            var date=session.getSessionDate();var category=exercise.getExerciseVariant().getExercise().getExerciseCategory();
            if(date.isBefore(from)||!date.isBefore(endExclusive)||!row.isCompleted()||row.isCircuitSkipped()
                    ||session.getStatus()!=com.gabri.fitcoreapi.workout.domain.WorkoutSessionStatus.COMPLETED
                    ||exercise.getCircuit()!=null||category!=ExerciseCategory.STRENGTH&&category!=ExerciseCategory.CORE
                    ||!(row.getReps()!=null&&row.getReps()>0||row.getDurationSeconds()!=null&&row.getDurationSeconds()>0))continue;
            if(row.getId()==null||!seen.add(row.getId()))continue;
            totals.merge(date,1L,Math::addExact);
        }
        return Collections.unmodifiableMap(totals);
    }
}
