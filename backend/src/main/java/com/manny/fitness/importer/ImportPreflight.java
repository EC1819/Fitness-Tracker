package com.manny.fitness.importer;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

// Every check that must pass before the import touches any data, in this order:
// 1. The target: where spring.datasource.url points must equal app.import.confirm-target. Uses the settings only.
// 2. The file: read into memory and checked by ImportFileChecker (fingerprint, format, totals, ids, every value).
// 3. The database, read only: it is the confirmed database, and Flyway's history shows V6 applied with no failures.
// Steps 1 and 2 never open a connection, so a wrong target or a wrong file stops before any database is contacted.
//
// HistoryImportApplication makes Hibernate wait for this bean, because Hibernate connects as soon as it starts. Spring
// calls afterPropertiesSet (from InitializingBean) once the bean is built, so these checks run during startup. When
// one fails, the refusal report is printed and startup stops.
@Component
@Profile(HistoryImportApplication.PROFILE)
public class ImportPreflight implements InitializingBean {

    static final String NOT_ON_V6 = "database is not on V6, deploy the app first";

    // What passed the checks, for HistoryImporter.
    public record Result(JdbcTarget target, String filePath, String sha256, ImportFile file, boolean commit) {
    }

    private final ImportSettings settings;
    private final Environment environment;
    private final ImportFileChecker checker;
    private final DataSource dataSource;
    private final PrintStream out;
    private Result result;

    // @Autowired: with two constructors, Spring needs to be told which one to use. The other one is for tests.
    @Autowired
    public ImportPreflight(ImportSettings settings, Environment environment, ImportFileChecker checker,
                           DataSource dataSource) {
        this(settings, environment, checker, dataSource, System.out);
    }

    ImportPreflight(ImportSettings settings, Environment environment, ImportFileChecker checker, DataSource dataSource,
                    PrintStream out) {
        this.settings = settings;
        this.environment = environment;
        this.checker = checker;
        this.dataSource = dataSource;
        this.out = out;
    }

    @Override
    public void afterPropertiesSet() {
        result = check();
    }

    public Result result() {
        if (result == null) {
            throw new IllegalStateException("the preflight checks haven't run");
        }
        return result;
    }

    Result check() {
        ImportReport report = new ImportReport();
        try {
            JdbcTarget target = checkTarget(report);
            String filePath = requireSetting(settings.file(), "app.import.file");
            report.file(filePath);
            byte[] bytes = readFile(filePath);
            ImportFile file = checker.check(bytes, settings.expectedSha256());
            String sha256 = ImportFileChecker.sha256(bytes);
            report.sha256Ok(sha256);
            checkDatabase(target);
            report.schemaOk();
            return new Result(target, filePath, sha256, file, settings.commit());
        } catch (ImportCheckException ex) {
            throw refuse(report, ex);
        } catch (DataAccessException ex) {
            throw refuse(report, new ImportCheckException("can't check the database: "
                    + ImportReport.describeSafely(ex)));
        }
    }

    private ImportCheckException refuse(ImportReport report, ImportCheckException ex) {
        report.refused(ex.getProblems());
        out.print(report.format());
        out.flush();
        return ex;
    }

    private JdbcTarget checkTarget(ImportReport report) {
        JdbcTarget target;
        try {
            target = JdbcTarget.parse(environment.getProperty("spring.datasource.url"));
        } catch (IllegalArgumentException ex) {
            throw new ImportCheckException(ex.getMessage());
        }
        report.target(target);
        String confirm = requireSetting(settings.confirmTarget(), "app.import.confirm-target");
        if (!confirm.equals(target.describe())) {
            throw new ImportCheckException("app.import.confirm-target is " + confirm + ", but the database URL points at "
                    + target.describe() + ". They must match exactly.");
        }
        return target;
    }

    private static String requireSetting(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new ImportCheckException(name + " is not set");
        }
        return value;
    }

    private static byte[] readFile(String filePath) {
        try {
            return Files.readAllBytes(Path.of(filePath));
        } catch (IOException ex) {
            throw new ImportCheckException("can't read app.import.file (" + ex.getClass().getSimpleName() + ")");
        }
    }

    // ddl-auto=validate checks tables and columns, not constraints, so the version has to come from Flyway's history.
    // to_regclass gives null for a missing table instead of an error.
    private void checkDatabase(JdbcTarget target) {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String database = jdbc.queryForObject("SELECT current_database()", String.class);
        if (!target.database().equals(database)) {
            throw new ImportCheckException("connected to database " + database + ", not the confirmed "
                    + target.database());
        }
        String history = jdbc.queryForObject("SELECT to_regclass('flyway_schema_history')::text", String.class);
        if (history == null) {
            throw new ImportCheckException(NOT_ON_V6 + " (it has no flyway_schema_history table)");
        }
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT version, success FROM flyway_schema_history");
        boolean failed = rows.stream().anyMatch(row -> Boolean.FALSE.equals(row.get("success")));
        boolean v6 = rows.stream().anyMatch(row -> "6".equals(row.get("version")) && Boolean.TRUE.equals(row.get("success")));
        if (failed) {
            throw new ImportCheckException(NOT_ON_V6 + " (Flyway's history has a failed migration)");
        }
        if (!v6) {
            throw new ImportCheckException(NOT_ON_V6 + " (Flyway's history has no successful version 6)");
        }
    }
}
