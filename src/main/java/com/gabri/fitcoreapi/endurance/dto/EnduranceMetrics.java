package com.gabri.fitcoreapi.endurance.dto;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Never treat missing distance or moving time as a measured zero. */
public record EnduranceMetrics(BigDecimal speedKmh, BigDecimal paceSecondsPerKm, String timeBasis) {
    public static EnduranceMetrics from(BigDecimal distance, Integer elapsed, Integer moving) {
        Integer time=moving!=null?moving:elapsed;
        if(distance==null || time==null || time<=0 || distance.signum()<0)
            return new EnduranceMetrics(null,null,null);
        var speed=distance.multiply(new BigDecimal("3.6")).divide(BigDecimal.valueOf(time),2,RoundingMode.HALF_UP);
        var pace=distance.signum()==0?null:BigDecimal.valueOf(time).multiply(BigDecimal.valueOf(1000))
                .divide(distance,0,RoundingMode.HALF_UP);
        return new EnduranceMetrics(speed,pace,moving!=null?"MOVING":"ELAPSED");
    }
}
