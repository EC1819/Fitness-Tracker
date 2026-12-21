package com.manny.fitness.importer;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The normal app (and so every test that starts it) scans the importer package too, but the "import" profile keeps every
// import bean out: no runner, no importer, no settings. Like the other database tests it uses its own throwaway schema.
// The app.auth values are dummy test-only values, not real secrets.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ImportRunnerNotActiveTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ImportRunnerNotActiveTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + ImportRunnerNotActiveTest.SCHEMA,
        "app.auth.username=test-user",
        "app.auth.password-hash=not-used-by-this-test",
        "app.auth.jwt-secret=MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=",
        "app.auth.token-days=1"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ImportRunnerNotActiveTest {

    static final String SCHEMA = "import_runner_not_active_test";

    @Autowired
    private ApplicationContext context;

    @Autowired
    private JdbcTemplate jdbc;

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void theNormalAppHasNoImportBeans() {
        for (Class<?> type : List.of(HistoryImportApplication.class, HistoryImportRunner.class, HistoryImporter.class,
                ImportPreflight.class, ImportSettings.class, ImportFileChecker.class)) {
            assertTrue(context.getBeansOfType(type).isEmpty(), type.getSimpleName() + " must not be in the normal app");
        }
        assertTrue(context.getBeansOfType(ApplicationRunner.class).values().stream()
                .noneMatch(runner -> runner.getClass().getPackageName().equals(HistoryImporter.class.getPackageName())));
        assertFalse(List.of(context.getEnvironment().getActiveProfiles()).contains(HistoryImportApplication.PROFILE));
    }
}
