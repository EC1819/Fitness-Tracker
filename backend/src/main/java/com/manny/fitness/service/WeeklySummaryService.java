package com.manny.fitness.service;

import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.CheckIn;
import com.manny.fitness.dto.WeeklySummaryResponse.Climbing;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.dto.WeeklySummaryResponse.OtherWorkout;
import com.manny.fitness.dto.WeeklySummaryResponse.Sets;
import com.manny.fitness.model.WorkoutSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

// Builds the weekly report with plain SQL. It only reads, and it joins several tables, so JdbcClient is a better
// fit than entities: nothing here is created or edited, and the result is not a table row.
// The caller passes a Monday. weekEnd = weekStart + 6 days, so the range is exactly seven days (Monday to Sunday).
// Lifting only counts "current training" (CurrentTraining: source APP, dated on or after app.plan-start-date). Lift days
// planned before that date are history: not listed, never "missed", no planned sets. The week's workouts that don't
// make a plan day done are listed in otherWorkouts, which only shows them and changes no count.
@Service
public class WeeklySummaryService {

    // A: Query 2 of the design doc for any week. LEFT JOIN keeps lift days with no workout (they are "missed").
    // The ON clause holds the date range so a workout from another week cannot make a day look done.
    // planned_date puts the weekday on the calendar: Monday + (day_of_week - 1).
    // Only current-training workouts can match (they sit in the ON clause too, so a day without one stays "missed"),
    // and the WHERE drops the days planned before the plan start date.
    private static final String LIFTS_SQL = """
            SELECT pd.day_of_week,
                   pd.name,
                   CAST(:weekStart AS date) + (pd.day_of_week - 1) AS planned_date,
                   w.workout_date,
                   CASE WHEN w.id IS NULL THEN 'missed' ELSE 'done' END AS status
            FROM program_days pd
                     LEFT JOIN workouts w
                               ON w.program_day_id = pd.id
                                   AND w.workout_date BETWEEN :weekStart AND :weekEnd
                                   AND %s
            WHERE pd.session_type = 'LIFT'
              AND CAST(:weekStart AS date) + (pd.day_of_week - 1) >= :planStart
            ORDER BY pd.day_of_week, w.workout_date
            """.formatted(CurrentTraining.SQL);

    // B: two CTEs (named sub-queries) that each return one row, then one row that puts them side by side.
    // COALESCE: SUM over zero rows is NULL, not 0, so an empty plan would give a null instead of 0.
    // "planned" uses the current weekly template (see design doc), but only the lift days that fall on or after the
    // plan start date in this week. "done" counts only the sets of current-training workouts.
    private static final String SETS_SQL = """
            WITH planned AS (
                SELECT COALESCE(SUM(pe.sets), 0) AS planned_sets
                FROM program_days pd
                         JOIN planned_exercises pe ON pe.program_day_id = pd.id
                WHERE pd.session_type = 'LIFT'
                  AND CAST(:weekStart AS date) + (pd.day_of_week - 1) >= :planStart
            ),
                 done AS (
                     SELECT COUNT(*) AS done_sets
                     FROM workouts w
                              JOIN exercise_sets es ON es.workout_id = w.id
                     WHERE w.workout_date BETWEEN :weekStart AND :weekEnd
                       AND %s
                 )
            SELECT planned.planned_sets, done.done_sets
            FROM planned,
                 done
            """.formatted(CurrentTraining.SQL);

    // E: the week's workouts that don't make a plan day done: every workout without a plan day, and linked ones that
    // aren't current training. counts_toward_sets is the current-training rule itself, so it is true exactly for the
    // workouts whose sets "done" (query B) counts: an extra session after the start date, not linked to the plan.
    // LEFT JOIN keeps a workout with no sets (0 sets, 0 exercises). COUNT(es.id) skips the NULLs that adds.
    // GROUP BY w.id is enough to select w's other columns: id is the primary key, so they can't differ in a group.
    // exercise_count is the number of different exercise names that have sets.
    private static final String OTHER_WORKOUTS_SQL = """
            SELECT w.id,
                   w.workout_date,
                   w.source,
                   COUNT(DISTINCT es.exercise_name) AS exercise_count,
                   COUNT(es.id)                     AS set_count,
                   %1$s                             AS counts_toward_sets
            FROM workouts w
                     LEFT JOIN exercise_sets es ON es.workout_id = w.id
            WHERE w.workout_date BETWEEN :weekStart AND :weekEnd
              AND (w.program_day_id IS NULL OR NOT %1$s)
            GROUP BY w.id
            ORDER BY w.workout_date, w.id
            """.formatted(CurrentTraining.SQL);

    // C: no GROUP BY, so this is one aggregate over the whole week and it always returns exactly one row.
    // LEFT JOIN: a session with no climbs still counts as a session.
    // COUNT(DISTINCT cs.id): the join repeats a session once per climb, so a plain COUNT(cs.id) would count twice.
    // COUNT(c.id) skips NULLs, so a session without climbs adds 0 climbs (COUNT(*) would add 1).
    // FILTER (WHERE ...) makes an aggregate look only at the rows that match. A flash is a send on attempt 1.
    private static final String CLIMBING_SQL = """
            SELECT COUNT(DISTINCT cs.id)                                AS sessions,
                   COUNT(c.id)                                          AS climbs,
                   COUNT(c.id) FILTER (WHERE c.sent)                    AS sends,
                   COUNT(c.id) FILTER (WHERE c.sent AND c.attempts = 1) AS flashes,
                   MAX(c.grade) FILTER (WHERE c.sent)                   AS hardest_send
            FROM climb_sessions cs
                     LEFT JOIN climbs c ON c.climb_session_id = cs.id
            WHERE cs.session_date BETWEEN :weekStart AND :weekEnd
            """;

    // D: LAG looks at the previous row of the ordered result. It must run inside the CTE, over ALL check-ins.
    // If the WHERE week_start = :weekStart came first, only one row would be left and LAG would have nothing to
    // look at, so weight_change would always be NULL. Filtering in the outer query happens after LAG is computed.
    // LAG(week_start) is also read so the change only counts when the previous check-in is exactly 7 days earlier.
    // If a week was skipped, the result is NULL instead of a change over several weeks. A NULL weight on either
    // side also gives NULL, because NULL minus anything is NULL.
    private static final String CHECK_IN_SQL = """
            WITH with_previous AS (
                SELECT week_start,
                       average_weight_lbs,
                       waist_inches,
                       notes,
                       LAG(average_weight_lbs) OVER (ORDER BY week_start) AS previous_weight,
                       LAG(week_start) OVER (ORDER BY week_start)         AS previous_week_start
                FROM weekly_checkins
            )
            SELECT week_start,
                   average_weight_lbs,
                   waist_inches,
                   notes,
                   CASE
                       WHEN previous_week_start = week_start - 7 THEN average_weight_lbs - previous_weight
                       END AS weight_change
            FROM with_previous
            WHERE week_start = :weekStart
            """;

    private final JdbcClient jdbc;
    private final LocalDate planStart;

    public WeeklySummaryService(JdbcClient jdbc, CurrentTraining currentTraining) {
        this.jdbc = jdbc;
        this.planStart = currentTraining.planStart();
    }

    // weekStart must already be a Monday; the controller checks that.
    @Transactional(readOnly = true)
    public WeeklySummaryResponse getSummary(LocalDate weekStart) {
        LocalDate weekEnd = weekStart.plusDays(6);
        return new WeeklySummaryResponse(weekStart, weekEnd, lifts(weekStart, weekEnd), sets(weekStart, weekEnd),
                climbing(weekStart, weekEnd), checkIn(weekStart), planStart, otherWorkouts(weekStart, weekEnd));
    }

    private List<LiftDay> lifts(LocalDate weekStart, LocalDate weekEnd) {
        return jdbc.sql(LIFTS_SQL)
                .param("weekStart", weekStart)
                .param("weekEnd", weekEnd)
                .param("planStart", planStart)
                .query((rs, rowNum) -> new LiftDay(
                        rs.getInt("day_of_week"),
                        rs.getString("name"),
                        rs.getObject("planned_date", LocalDate.class),
                        rs.getObject("workout_date", LocalDate.class),
                        rs.getString("status")))
                .list();
    }

    private Sets sets(LocalDate weekStart, LocalDate weekEnd) {
        return jdbc.sql(SETS_SQL)
                .param("weekStart", weekStart)
                .param("weekEnd", weekEnd)
                .param("planStart", planStart)
                .query((rs, rowNum) -> new Sets(rs.getLong("planned_sets"), rs.getLong("done_sets")))
                .single();
    }

    private List<OtherWorkout> otherWorkouts(LocalDate weekStart, LocalDate weekEnd) {
        return jdbc.sql(OTHER_WORKOUTS_SQL)
                .param("weekStart", weekStart)
                .param("weekEnd", weekEnd)
                .param("planStart", planStart)
                .query((rs, rowNum) -> new OtherWorkout(
                        rs.getLong("id"),
                        rs.getObject("workout_date", LocalDate.class),
                        WorkoutSource.valueOf(rs.getString("source")),
                        rs.getLong("exercise_count"),
                        rs.getLong("set_count"),
                        rs.getBoolean("counts_toward_sets")))
                .list();
    }

    private Climbing climbing(LocalDate weekStart, LocalDate weekEnd) {
        return jdbc.sql(CLIMBING_SQL)
                .param("weekStart", weekStart)
                .param("weekEnd", weekEnd)
                .query((rs, rowNum) -> new Climbing(
                        rs.getLong("sessions"),
                        rs.getLong("climbs"),
                        rs.getLong("sends"),
                        rs.getLong("flashes"),
                        rs.getObject("hardest_send", Integer.class)))
                .single();
    }

    // Returns null when there is no check-in for the week. The report does not invent one.
    private CheckIn checkIn(LocalDate weekStart) {
        return jdbc.sql(CHECK_IN_SQL)
                .param("weekStart", weekStart)
                .query((rs, rowNum) -> new CheckIn(
                        rs.getObject("week_start", LocalDate.class),
                        rs.getBigDecimal("average_weight_lbs"),
                        rs.getBigDecimal("waist_inches"),
                        rs.getString("notes"),
                        rs.getObject("weight_change", BigDecimal.class)))
                .optional()
                .orElse(null);
    }
}
