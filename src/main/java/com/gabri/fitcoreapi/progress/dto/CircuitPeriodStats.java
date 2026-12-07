package com.gabri.fitcoreapi.progress.dto;

import com.gabri.fitcoreapi.workout.domain.WorkoutSession;
import com.gabri.fitcoreapi.workout.domain.WorkoutSessionStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Counts prescribed station-round slots once, independent of global performed-set totals. */
public record CircuitPeriodStats(long circuits,long plannedStations,long performedStations,long skippedStations,
        long pendingStations,long fullyPerformedCircuits,BigDecimal performedPercent) {
    public static CircuitPeriodStats empty(){return new CircuitPeriodStats(0,0,0,0,0,0,null);}
    public static CircuitPeriodStats from(List<WorkoutSession> sessions){
        long circuits=0,planned=0,performed=0,skipped=0,full=0;
        for(var session:sessions){
            if(session.getStatus()!=WorkoutSessionStatus.COMPLETED)continue;
            for(var c:session.getCircuits()){
                var p=c.progress();
                circuits++;planned+=p.total();performed+=p.performed();skipped+=p.skipped();
                if(p.total()>0&&p.performed()==p.total())full++;
            }
        }
        var percent=planned==0?null:BigDecimal.valueOf(performed).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(planned),2,RoundingMode.HALF_UP);
        return new CircuitPeriodStats(circuits,planned,performed,skipped,planned-performed-skipped,full,percent);
    }
}
