package com.manny.fitness.service;

import com.manny.fitness.config.PlanProperties;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutSource;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

// The one place that says what "current training" is: a workout saved in the app (source APP) dated on or after the
// plan start date (app.plan-start-date). Everything else (IMPORT history, app workouts from before the start) is
// history: it is still shown, but it never counts toward the plan.
//
// The rule is needed in two forms: as SQL for the JdbcClient queries, and as Java for the workouts Hibernate loads.
// Both live here, next to each other, so they can't drift apart without this file changing (CurrentTrainingTest
// checks that they agree on the same rows).
@Component
public class CurrentTraining {

    // The SQL form. The query must call the workouts table "w" and bind :planStart (see bind below).
    public static final String SQL = "(w.source = 'APP' AND w.workout_date >= :planStart)";

    // For the endpoints with a scope: with ALL_TIME, :allTime is true and every workout passes. With CURRENT it is
    // false, so only the rule above decides. The query must also bind :allTime.
    public static final String SQL_IN_SCOPE = "(:allTime OR " + SQL + ")";

    private final LocalDate planStart;

    public CurrentTraining(PlanProperties plan) {
        this.planStart = plan.planStartDate();
    }

    public LocalDate planStart() {
        return planStart;
    }

    // The Java form of SQL above.
    public boolean isCurrent(Workout workout) {
        return workout.getSource() == WorkoutSource.APP && !workout.getWorkoutDate().isBefore(planStart);
    }

    // Binds the parameters that SQL_IN_SCOPE uses. (SQL alone only needs planStart.)
    public StatementSpec bind(StatementSpec statement, HistoryScope scope) {
        return statement.param("planStart", planStart).param("allTime", scope == HistoryScope.ALL_TIME);
    }
}
