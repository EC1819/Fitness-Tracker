package com.manny.fitness.importer;

import com.manny.fitness.importer.ImportFile.ImportedExercise;
import com.manny.fitness.importer.ImportFile.ImportedSet;
import com.manny.fitness.importer.ImportFile.ImportedWorkout;
import com.manny.fitness.service.WorkoutService;
import jakarta.persistence.EntityManager;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

// Imports the checked file in ONE transaction: every workout through WorkoutService.importWorkout (as IMPORT), then
// the post-insert checks. A dry run (the default) does all of it and then rolls back. A commit only commits when every
// workout went in and every check passed. Any error rolls back everything, so the database ends up with all of the
// file or none of it.
//
// importWorkout uses its own TransactionTemplate. Because this one is already open, it joins it (propagation REQUIRED)
// instead of committing on its own, which is what makes the dry run and the rollback complete.
// A workout whose clientId is already saved counts as "already imported" and is not inserted again (importWorkout
// returns created = false for it), so running the import twice is safe.
@Component
@Profile(HistoryImportApplication.PROFILE)
public class HistoryImporter {

    private final WorkoutService workoutService;
    private final TransactionTemplate transaction;
    private final JdbcTemplate jdbc;
    private final EntityManager entityManager;

    public HistoryImporter(WorkoutService workoutService, PlatformTransactionManager transactionManager,
                           JdbcTemplate jdbc, EntityManager entityManager) {
        this.workoutService = workoutService;
        this.transaction = new TransactionTemplate(transactionManager);
        this.jdbc = jdbc;
        this.entityManager = entityManager;
    }

    public ImportReport run(ImportPreflight.Result preflight) {
        ImportFile file = preflight.file();
        ImportReport report = ImportReport.after(preflight);
        String[] current = {null}; // the importKey being imported, for the error message
        try {
            transaction.executeWithoutResult(status -> {
                for (ImportedWorkout workout : file.workouts()) {
                    current[0] = workout.importKey();
                    WorkoutService.SavedWorkout saved =
                            workoutService.importWorkout(workout.toRequest(), workout.plannedNamesByPosition());
                    report.workout(workout, saved.created());
                }
                current[0] = null;
                // Hibernate may still hold rows in memory. flush() sends them, so the SQL checks below see them. They
                // run on the same connection, inside the same transaction.
                entityManager.flush();
                List<String> problems = postInsertProblems(file);
                if (!problems.isEmpty()) {
                    throw new ImportCheckException(problems);
                }
                report.checksPassed();
                if (!preflight.commit()) {
                    status.setRollbackOnly(); // dry run: undo it all when the transaction ends
                }
            });
            report.finish(preflight.commit() ? ImportReport.Outcome.COMMITTED
                    : ImportReport.Outcome.DRY_RUN_ROLLED_BACK);
        } catch (RuntimeException ex) {
            String where = current[0] == null ? "" : "at workout " + current[0] + ": ";
            report.failed(where + ImportReport.describeSafely(ex));
        }
        return report;
    }

    // Read back what is now saved for the file's clientIds and compare it with the file.
    private List<String> postInsertProblems(ImportFile file) {
        ImportFile.Expected expected = file.expected();
        List<UUID> clientIds = file.workouts().stream().map(ImportedWorkout::clientId).toList();
        String in = "(" + String.join(", ", Collections.nCopies(clientIds.size(), "?")) + ")";
        Object[] ids = clientIds.toArray();
        List<String> problems = new ArrayList<>();

        jdbc.query("SELECT COUNT(*) AS total, COUNT(*) FILTER (WHERE source = 'IMPORT') AS imported, "
                + "MIN(workout_date) AS first, MAX(workout_date) AS last FROM workouts WHERE client_id IN " + in, rs -> {
            int total = rs.getInt("total");
            int imported = rs.getInt("imported");
            LocalDate first = rs.getObject("first", LocalDate.class);
            LocalDate last = rs.getObject("last", LocalDate.class);
            if (total != expected.workouts() || imported != expected.workouts()) {
                problems.add("expected " + expected.workouts() + " IMPORT workouts with the file's clientIds, found "
                        + total + " workouts of which " + imported + " are IMPORT");
            }
            if (!expected.firstDate().equals(first) || !expected.lastDate().equals(last)) {
                problems.add("expected dates " + expected.firstDate() + " to " + expected.lastDate() + ", found "
                        + first + " to " + last);
            }
        }, ids);

        Integer entries = jdbc.queryForObject("SELECT COUNT(*) FROM workout_exercises we "
                + "JOIN workouts w ON w.id = we.workout_id WHERE w.client_id IN " + in, Integer.class, ids);
        if (!Objects.equals(entries, expected.exerciseEntries())) {
            problems.add("expected " + expected.exerciseEntries() + " exercise entries, found " + entries);
        }
        Integer sets = jdbc.queryForObject("SELECT COUNT(*) FROM exercise_sets s "
                + "JOIN workouts w ON w.id = s.workout_id WHERE w.client_id IN " + in, Integer.class, ids);
        if (!Objects.equals(sets, expected.sets())) {
            problems.add("expected " + expected.sets() + " sets, found " + sets);
        }
        // A set must point at an exercise of its own workout, with the same name.
        Integer orphans = jdbc.queryForObject("SELECT COUNT(*) FROM exercise_sets s "
                + "JOIN workouts w ON w.id = s.workout_id "
                + "LEFT JOIN workout_exercises we ON we.id = s.workout_exercise_id "
                + "WHERE w.client_id IN " + in + " AND (we.id IS NULL OR we.workout_id <> s.workout_id "
                + "OR we.exercise_name <> s.exercise_name)", Integer.class, ids);
        if (!Objects.equals(orphans, 0)) {
            problems.add(orphans + " sets have no exercise, or one from another workout or with another name");
        }

        Map<String, BigDecimal> heaviestSaved = new HashMap<>();
        jdbc.query("SELECT s.exercise_name, MAX(s.weight_lbs) AS heaviest FROM exercise_sets s "
                        + "JOIN workouts w ON w.id = s.workout_id WHERE w.client_id IN " + in + " GROUP BY s.exercise_name",
                rs -> {
                    heaviestSaved.put(rs.getString("exercise_name"), rs.getBigDecimal("heaviest"));
                }, ids);
        Map<String, BigDecimal> heaviestInFile = heaviestByName(file);
        long differing = heaviestInFile.entrySet().stream().filter(entry -> {
            BigDecimal saved = heaviestSaved.get(entry.getKey());
            return saved == null || saved.compareTo(entry.getValue()) != 0;
        }).count();
        if (differing > 0 || heaviestSaved.size() != heaviestInFile.size()) {
            problems.add("the heaviest set differs from the file for " + differing + " exercise names ("
                    + heaviestSaved.size() + " names saved, " + heaviestInFile.size() + " in the file)");
        }

        // Each planned name is saved as text on the right exercise, with no planned slot.
        Map<String, String> plannedSaved = new HashMap<>();
        int[] linked = {0};
        jdbc.query("SELECT w.client_id, we.position, we.planned_exercise_name, we.planned_exercise_id "
                + "FROM workout_exercises we JOIN workouts w ON w.id = we.workout_id WHERE w.client_id IN " + in, rs -> {
            plannedSaved.put(rs.getObject("client_id", UUID.class) + "/" + rs.getInt("position"),
                    rs.getString("planned_exercise_name"));
            if (rs.getObject("planned_exercise_id") != null) {
                linked[0]++;
            }
        }, ids);
        int plannedDiffering = 0;
        for (ImportedWorkout workout : file.workouts()) {
            for (ImportedExercise exercise : workout.exercises()) {
                String key = workout.clientId() + "/" + exercise.position();
                if (!plannedSaved.containsKey(key) || !Objects.equals(plannedSaved.get(key), exercise.replacesPlanned())) {
                    plannedDiffering++;
                }
            }
        }
        if (plannedDiffering > 0 || linked[0] > 0) {
            problems.add(plannedDiffering + " exercises have a planned name that differs from replacesPlanned, and "
                    + linked[0] + " are linked to a planned slot");
        }
        return problems;
    }

    private static Map<String, BigDecimal> heaviestByName(ImportFile file) {
        Map<String, BigDecimal> heaviest = new HashMap<>();
        for (ImportedWorkout workout : file.workouts()) {
            for (ImportedExercise exercise : workout.exercises()) {
                for (ImportedSet set : exercise.sets()) {
                    heaviest.merge(exercise.exerciseName(), set.weightLbs(), BigDecimal::max);
                }
            }
        }
        return heaviest;
    }
}
