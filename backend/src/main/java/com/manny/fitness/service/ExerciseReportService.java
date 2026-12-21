package com.manny.fitness.service;

import com.manny.fitness.dto.BestSetRow;
import com.manny.fitness.model.WorkoutSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// Read-only report over the logged lifting sets, in plain SQL (nothing is created or edited here).
@Service
public class ExerciseReportService {

    // Query E (best set per exercise).
    // ROW_NUMBER numbers the sets of each exercise (PARTITION BY) from best to worst (ORDER BY). rn = 1 is the best.
    // The ORDER BY ends with es.id, which is unique, so two otherwise identical sets still get different numbers
    // and the result is the same on every run.
    // "rn = 1" is filtered OUTSIDE the CTE: window functions run after WHERE, so WHERE rn = 1 in the same SELECT
    // would be an error (the column does not exist yet when WHERE runs).
    // The WHERE inside the CTE applies the scope BEFORE ranking, so with CURRENT the best set is the best one of
    // current training, not the all-time best thrown away because it was imported.
    private static final String BEST_SETS_SQL = """
            WITH ranked AS (
                SELECT es.exercise_name, es.weight_lbs, es.reps, w.workout_date, w.source,
                       ROW_NUMBER() OVER (PARTITION BY es.exercise_name
                                          ORDER BY es.weight_lbs DESC, es.reps DESC, w.workout_date DESC, es.id DESC) AS rn
                FROM exercise_sets es
                JOIN workouts w ON w.id = es.workout_id
                WHERE %s
            )
            SELECT exercise_name, weight_lbs, reps, workout_date, source FROM ranked WHERE rn = 1 ORDER BY exercise_name
            """.formatted(CurrentTraining.SQL_IN_SCOPE);

    private final JdbcClient jdbc;
    private final CurrentTraining currentTraining;

    public ExerciseReportService(JdbcClient jdbc, CurrentTraining currentTraining) {
        this.jdbc = jdbc;
        this.currentTraining = currentTraining;
    }

    @Transactional(readOnly = true)
    public List<BestSetRow> bestSets(HistoryScope scope) {
        return currentTraining.bind(jdbc.sql(BEST_SETS_SQL), scope)
                .query((rs, rowNum) -> new BestSetRow(
                        rs.getString("exercise_name"),
                        rs.getBigDecimal("weight_lbs"),
                        rs.getInt("reps"),
                        rs.getObject("workout_date", LocalDate.class),
                        WorkoutSource.valueOf(rs.getString("source"))))
                .list();
    }
}
