package com.gabri.fitcoreapi.workout.domain;

/** Shared scheduling contract for template and saved-day circuits. */
final class CircuitRules {
    private CircuitRules() {}
    static void validate(int first, int last, int rounds, int transitionRest, int roundRest) {
        if (first < 1 || last <= first)
            throw new IllegalArgumentException("Circuit needs at least two contiguous stations");
        if (rounds < 1 || rounds > 30 || transitionRest < 0 || roundRest < 0)
            throw new IllegalArgumentException("Invalid circuit rounds or rest");
    }
    static void validateStation(Integer sets, Integer rest) {
        if (!Integer.valueOf(1).equals(sets) || !Integer.valueOf(0).equals(rest))
            throw new IllegalArgumentException("Circuit stations require one set per round and circuit-owned rest");
    }
    static long stationSets(int first, int last, int rounds) {
        return ((long) last - first + 1) * rounds;
    }
    static long restSeconds(int first, int last, int rounds, int transitionRest, int roundRest) {
        return Math.addExact(Math.multiplyExact((long) rounds * (last - first), transitionRest),
                (long) (rounds - 1) * roundRest);
    }
}
