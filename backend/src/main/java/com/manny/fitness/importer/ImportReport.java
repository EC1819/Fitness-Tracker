package com.manny.fitness.importer;

import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.importer.ImportFile.ImportedWorkout;
import jakarta.validation.ConstraintViolationException;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

// What one run did, printed at the end. On purpose it only ever holds the target (host, port, database), the file path,
// the fingerprint, dates, importKeys, counts and the outcome, never a note, a log line or an exercise name. That makes
// the printout safe to keep in a terminal history or paste into a chat.
public class ImportReport {

    public enum Outcome {
        DRY_RUN_ROLLED_BACK("DRY RUN, ROLLED BACK"),
        COMMITTED("COMMITTED"),
        FAILED_ROLLED_BACK("FAILED, ROLLED BACK (nothing from this run was saved)"),
        REFUSED("REFUSED (nothing was imported)");

        private final String label;

        Outcome(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public record WorkoutLine(LocalDate date, String importKey, int exercises, int sets, boolean created) {
    }

    private JdbcTarget target;
    private String file;
    private String sha256;
    private boolean schemaOk;
    private Boolean commit;
    private final List<WorkoutLine> workouts = new ArrayList<>();
    private boolean checksPassed;
    private Outcome outcome;
    private final List<String> problems = new ArrayList<>();

    ImportReport target(JdbcTarget target) {
        this.target = target;
        return this;
    }

    ImportReport file(String file) {
        this.file = file;
        return this;
    }

    ImportReport sha256Ok(String sha256) {
        this.sha256 = sha256;
        return this;
    }

    ImportReport schemaOk() {
        this.schemaOk = true;
        return this;
    }

    // Starts the import part of the report from what the preflight checked.
    static ImportReport after(ImportPreflight.Result preflight) {
        ImportReport report = new ImportReport().target(preflight.target()).file(preflight.filePath())
                .sha256Ok(preflight.sha256()).schemaOk();
        report.commit = preflight.commit();
        return report;
    }

    void workout(ImportedWorkout workout, boolean created) {
        workouts.add(new WorkoutLine(workout.workoutDate(), workout.importKey(), workout.exercises().size(),
                workout.setCount(), created));
    }

    void checksPassed() {
        this.checksPassed = true;
    }

    void finish(Outcome outcome) {
        this.outcome = outcome;
    }

    void failed(String problem) {
        this.outcome = Outcome.FAILED_ROLLED_BACK;
        this.problems.add(problem);
    }

    void refused(List<String> refusalProblems) {
        this.outcome = Outcome.REFUSED;
        this.problems.addAll(refusalProblems);
    }

    public Outcome outcome() {
        return outcome;
    }

    public boolean succeeded() {
        return outcome == Outcome.DRY_RUN_ROLLED_BACK || outcome == Outcome.COMMITTED;
    }

    public List<WorkoutLine> workouts() {
        return List.copyOf(workouts);
    }

    public List<String> problems() {
        return List.copyOf(problems);
    }

    public long newCount() {
        return workouts.stream().filter(WorkoutLine::created).count();
    }

    public long alreadyImportedCount() {
        return workouts.stream().filter(line -> !line.created()).count();
    }

    public String format() {
        StringBuilder text = new StringBuilder();
        text.append(System.lineSeparator()).append("=== History import ===").append(System.lineSeparator());
        line(text, "Target", target == null ? "not known" : target.describe());
        line(text, "File", file == null ? "not known" : file);
        line(text, "SHA-256", sha256 == null ? "not checked" : "OK " + sha256);
        line(text, "Schema", schemaOk ? "V6 OK (Flyway history)" : "not checked");
        if (commit != null) {
            line(text, "Mode", commit ? "COMMIT" : "DRY RUN");
        }
        if (!workouts.isEmpty()) {
            text.append(System.lineSeparator());
            for (WorkoutLine workout : workouts) {
                text.append(String.format("  %s  %-40s %2d exercises %3d sets  %s%n", workout.date(),
                        workout.importKey(), workout.exercises(), workout.sets(),
                        workout.created() ? "NEW" : "ALREADY IMPORTED"));
            }
            text.append(System.lineSeparator());
            LocalDate first = workouts.stream().map(WorkoutLine::date).min(LocalDate::compareTo).orElseThrow();
            LocalDate last = workouts.stream().map(WorkoutLine::date).max(LocalDate::compareTo).orElseThrow();
            line(text, "Totals", workouts.size() + " workouts (" + newCount() + " new, " + alreadyImportedCount()
                    + " already imported), " + workouts.stream().mapToInt(WorkoutLine::exercises).sum()
                    + " exercise entries, " + workouts.stream().mapToInt(WorkoutLine::sets).sum() + " sets, "
                    + first + " to " + last);
            line(text, "Checks", checksPassed ? "post-insert checks passed" : "post-insert checks did not pass");
        }
        for (String problem : problems) {
            line(text, "Problem", problem);
        }
        line(text, "Result", outcome == null ? "not finished" : outcome.label());
        return text.toString();
    }

    private static void line(StringBuilder text, String label, String value) {
        text.append(String.format("%-8s %s%n", label + ":", value));
    }

    // An error as text that can't contain workout data. Validation errors give field paths and rule messages; a
    // database error gives only its SQLState, because PostgreSQL's own message can repeat a whole failing row.
    static String describeSafely(Throwable ex) {
        if (ex instanceof ImportCheckException check) {
            return String.join("; ", check.getProblems());
        }
        if (ex instanceof ConstraintViolationException violations) {
            return violations.getConstraintViolations().stream()
                    .map(violation -> violation.getPropertyPath() + " " + violation.getMessage())
                    .sorted()
                    .collect(Collectors.joining("; "));
        }
        if (ex instanceof InvalidFieldException field) {
            return field.getField() + " " + field.getMessage();
        }
        for (Throwable cause = ex; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sql) {
                return "database error, SQLState " + sql.getSQLState() + " (" + ex.getClass().getSimpleName()
                        + "; details hidden so that no workout data is printed)";
            }
        }
        return ex.getClass().getSimpleName() + " (details hidden so that no workout data is printed)";
    }
}
