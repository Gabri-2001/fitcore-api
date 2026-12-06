package com.gabri.fitcoreapi.workout.domain;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.gabri.fitcoreapi.workout.domain.WorkoutDayTemplate.ExperienceLevel.*;
import static com.gabri.fitcoreapi.workout.domain.WorkoutWeekTemplate.ProgramGoal.*;

class WorkoutWeekTemplateTest {
    private WorkoutDayTemplate rest(int version) {
        return new WorkoutDayTemplate("rest", version, "Rest", WorkoutDayType.REST, BEGINNER, null, "test");
    }
    private WorkoutDayTemplate active(int version, WorkoutDayTemplate.ExperienceLevel level) {
        var day = new WorkoutDayTemplate("walk", version, "Walk", WorkoutDayType.CARDIO, level, null, "test");
        day.addCardioBlock(1, new CardioPrescription(CardioPrescription.Modality.WALK,
                CardioPrescription.Phase.MAIN, CardioPrescription.Intensity.MODERATE, 600, 900, null), "Walk");
        return day;
    }
    private List<WorkoutWeekTemplate.DaySelection> slots(WorkoutDayTemplate a, WorkoutDayTemplate b) {
        var rest = rest(2);
        var days = new ArrayList<WorkoutWeekTemplate.DaySelection>();
        for (int i = 1; i <= 7; i++)
            days.add(new WorkoutWeekTemplate.DaySelection(i, i == 1 ? a : i == 4 ? b : rest, null));
        return days;
    }
    private WorkoutWeekTemplate week(int version, List<WorkoutWeekTemplate.DaySelection> slots) {
        return new WorkoutWeekTemplate("walk-week", version, "Walking week", null, BEGINNER,
                Set.of(AEROBIC_ENDURANCE, GENERAL_FITNESS), "Initial practice", "test", null, slots);
    }
    @Test void pinsVersionsAndAllowsRepeatedOccurrencesInSortedImmutableView() {
        var day = active(2, BEGINNER);
        var input = slots(day, day);
        Collections.reverse(input);
        var week = week(1, input);
        input.clear();
        assertEquals(List.of(1,2,3,4,5,6,7), week.getDays().stream().map(WorkoutWeekTemplateDay::getDayIndex).toList());
        assertSame(day, week.getDays().get(0).getDayTemplate());
        assertSame(day, week.getDays().get(3).getDayTemplate());
        assertNotSame(week.getDays().get(0), week.getDays().get(3));
        assertEquals(2, week.getActiveDayCount());
        assertEquals(WorkoutWeekTemplate.ReviewStatus.UNDER_REVIEW, week.getReviewStatus());
        assertEquals(WorkoutWeekTemplate.PublicationStatus.INTERNAL, week.getPublicationStatus());
        assertThrows(UnsupportedOperationException.class, () -> week.getDays().clear());
        assertThrows(UnsupportedOperationException.class, () -> week.getGoals().clear());
        var revised = week(2, slots(active(3, BEGINNER), day));
        assertEquals(2, week.getDays().getFirst().getDayTemplate().getVersion());
        assertEquals(3, revised.getDays().getFirst().getDayTemplate().getVersion());
    }
    @Test void rejectsMissingDuplicateOrOutOfRangeSlots() {
        var day = active(2, BEGINNER);
        var input = slots(day, day);
        input.removeLast();
        assertThrows(IllegalArgumentException.class, () -> week(1, input));
        input.add(new WorkoutWeekTemplate.DaySelection(1, day, null));
        assertThrows(IllegalArgumentException.class, () -> week(1, input));
        assertThrows(IllegalArgumentException.class, () -> new WorkoutWeekTemplate.DaySelection(0, day, null));
        assertThrows(IllegalArgumentException.class, () -> new WorkoutWeekTemplate.DaySelection(8, day, null));
    }
    @Test void rejectsRestOnlyEmptyActiveDayAndIncompatibleLevel() {
        assertThrows(IllegalArgumentException.class, () -> week(1, slots(rest(1), rest(1))));
        var empty = new WorkoutDayTemplate("empty", 1, "Empty", WorkoutDayType.FULL_BODY, BEGINNER, null, "test");
        assertThrows(IllegalArgumentException.class, () -> week(1, slots(empty, active(2, BEGINNER))));
        assertThrows(IllegalArgumentException.class, () -> week(1, slots(active(2, ADVANCED), active(2, BEGINNER))));
    }
    @Test void rejectsEmptyGoalsAndInvalidVersion() {
        var day = active(2, BEGINNER);
        assertThrows(IllegalArgumentException.class, () -> week(0, slots(day, day)));
        assertThrows(IllegalArgumentException.class, () -> new WorkoutWeekTemplate("week", 1, "Week", null,
                BEGINNER, Set.of(), "rationale", "test", null, slots(day, day)));
    }
}
