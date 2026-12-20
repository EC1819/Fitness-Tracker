package com.manny.fitness.mcp;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.ChangeReason;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutExercise;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PainGuardTest {

    private static final List<Workout> WRIST_PAIN_ON_PRESS = List.of(
            workout(exercise("Incline press", null, null, "pain:wrist")));

    private static ProgramDayRequest day(int sets, String weight) {
        return new ProgramDayRequest(SessionType.LIFT, "Push", null, null,
                List.of(new PlannedExerciseRequest(1, "Incline press", sets, 8, 12, 1, 2,
                        weight == null ? null : new BigDecimal(weight))));
    }

    private static Workout workout(WorkoutExercise exercise) {
        Workout workout = new Workout(LocalDate.of(2026, 12, 14), null);
        workout.addExercise(exercise);
        return workout;
    }

    // planned is the exercise of the plan, or null when the workout wasn't linked to one.
    private static WorkoutExercise exercise(String name, String planned, ChangeReason reason, String... tags) {
        WorkoutExercise exercise = new WorkoutExercise(1, name, ExerciseStatus.DONE);
        if (planned != null) {
            exercise.fillSlot(new PlannedExercise(1, planned, 3, 8, 12, 1, 2, null));
        }
        exercise.describe(reason, null, List.of(tags));
        return exercise;
    }

    private static void assertRefused(String expected, ProgramDayRequest current, ProgramDayRequest proposed,
                                      List<Workout> recent) {
        assertEquals(List.of("Incline press: pain was logged on 2026-12-14, so a proposal can't " + expected
                + ". Hold or lower the load."), PainGuard.problems(current, proposed, recent));
    }

    private static void assertAllowed(ProgramDayRequest current, ProgramDayRequest proposed, List<Workout> recent) {
        assertTrue(PainGuard.problems(current, proposed, recent).isEmpty());
    }

    @Test
    void moreWeightOrMoreSetsIsRefused() {
        assertRefused("go above 70 lb", day(3, "70.00"), day(3, "72.5"), WRIST_PAIN_ON_PRESS);
        assertRefused("go from 3 to 4 sets", day(3, "70"), day(4, "70"), WRIST_PAIN_ON_PRESS);
    }

    @Test
    void holdingOrLoweringIsAllowed() {
        assertAllowed(day(3, "70"), day(3, "70.00"), WRIST_PAIN_ON_PRESS);
        assertAllowed(day(3, "70"), day(2, "60"), WRIST_PAIN_ON_PRESS);
        assertAllowed(day(3, "70"), day(3, null), WRIST_PAIN_ON_PRESS);
    }

    @Test
    void otherTagsDoNotLimitAnything() {
        assertAllowed(day(3, "70"), day(4, "80"),
                List.of(workout(exercise("Incline press", null, null, "felt_off", "wrist_wraps"))));
    }

    @Test
    void theNameIsComparedIgnoringCaseAndSpaces() {
        assertRefused("go above 70 lb", day(3, "70"), day(3, "75"),
                List.of(workout(exercise("incline  PRESS", null, null, "pain:shoulder"))));
    }

    // The substitute was fine. It's the planned exercise that hurt.
    @Test
    void swappingOutBecauseOfPainCountsForThePlannedExercise() {
        assertRefused("go above 70 lb", day(3, "70"), day(3, "75"),
                List.of(workout(exercise("Cable fly", "Incline press", ChangeReason.PAIN))));
        assertAllowed(day(3, "70"), day(3, "75"),
                List.of(workout(exercise("Cable fly", "Incline press", ChangeReason.EQUIPMENT_BUSY))));
    }

    @Test
    void aFirstWeightIsComparedWithWhatWasLifted() {
        Workout workout = workout(exercise("Incline press", null, null, "pain:wrist"));
        workout.addSet(new ExerciseSet("Incline press", 1, 8, new BigDecimal("65")));
        workout.addSet(new ExerciseSet("Incline press", 2, 8, new BigDecimal("60")));

        assertAllowed(day(3, null), day(3, "65"), List.of(workout));
        assertRefused("go above 65 lb", day(3, null), day(3, "70"), List.of(workout));
        assertRefused("set a first start weight, because there is no earlier one to compare it with",
                day(3, null), day(3, "70"), WRIST_PAIN_ON_PRESS);
    }

    @Test
    void addingItToADayIsRefused() {
        assertRefused("add it to this day", null, day(1, "20"), WRIST_PAIN_ON_PRESS);
    }
}
