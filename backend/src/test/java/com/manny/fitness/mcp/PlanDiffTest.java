package com.manny.fitness.mcp;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.SessionType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// PlanDiff is plain logic: two plans in, lines of text out. No mocks and no database.
class PlanDiffTest {

    private static PlannedExerciseRequest exercise(int position, String name, int sets, String weight,
                                                   String... alternatives) {
        return new PlannedExerciseRequest(position, name, sets, 8, 12, 1, 2,
                weight == null ? null : new BigDecimal(weight), List.of(alternatives));
    }

    private static ProgramDayRequest day(PlannedExerciseRequest... exercises) {
        return new ProgramDayRequest(SessionType.LIFT, "Pull", "Marino", LocalTime.of(17, 15), List.of(exercises));
    }

    @Test
    void theSamePlanHasNoLines() {
        assertEquals(List.of(), PlanDiff.between(
                day(exercise(1, "Row", 3, "70.00")), day(exercise(1, "row ", 3, "70"))));
    }

    @Test
    void changedFieldsOfOneExerciseShareALine() {
        assertEquals(List.of("Row: sets 3 → 4; start weight 70 lb → 72.5 lb"), PlanDiff.between(
                day(exercise(1, "Row", 3, "70.00")), day(exercise(1, "Row", 4, "72.50"))));
    }

    @Test
    void alternativesAreShown() {
        assertEquals(List.of("Row: alternatives Cable row → none"), PlanDiff.between(
                day(exercise(1, "Row", 3, null, "Cable row")), day(exercise(1, "Row", 3, null))));
    }

    @Test
    void addedRemovedAndReorderedExercises() {
        assertEquals(List.of(
                        "Added Curl: sets 2; reps 8–12; RIR 1–2; start weight none; alternatives none",
                        "Removed Squat",
                        "New order: Bench, Row, Curl"),
                PlanDiff.between(
                        day(exercise(1, "Row", 3, null), exercise(2, "Bench", 3, null), exercise(3, "Squat", 3, null)),
                        day(exercise(1, "Bench", 3, null), exercise(2, "Row", 3, null), exercise(3, "Curl", 2, null))));
    }

    @Test
    void dayFieldsAreShown() {
        ProgramDayRequest rest = new ProgramDayRequest(SessionType.REST, "Rest", null, null, List.of());

        assertEquals(List.of("name Pull → Rest", "type LIFT → REST", "time 17:15 → none", "place Marino → none"),
                PlanDiff.between(day(), rest));
    }

    @Test
    void aDayThatDidNotExistIsNew() {
        assertEquals(List.of("New day: name Pull; type LIFT; time 17:15; place Marino"),
                PlanDiff.between(null, day()));
    }

    @Test
    void theSameExerciseTwiceInADayIsComparedInOrder() {
        assertEquals(List.of("Row: sets 2 → 1"), PlanDiff.between(
                day(exercise(1, "Row", 3, null), exercise(2, "Row", 2, null)),
                day(exercise(1, "Row", 3, null), exercise(2, "Row", 1, null))));
    }
}
