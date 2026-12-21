package com.manny.fitness.importer;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.mock.env.MockEnvironment;
import tools.jackson.databind.node.ObjectNode;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// A wrong target or a wrong file must stop the run before any database is contacted. The DataSource here is a fake that
// writes down every call made to it; each test checks that the list stays empty. Nothing in this class connects anywhere.
class ImportPreflightTest {

    private static final String URL = "jdbc:postgresql://localhost:5432/preflight_never_connected?sslmode=disable";
    private static final String TARGET = "localhost:5432/preflight_never_connected";

    private static ValidatorFactory validatorFactory;
    private static ImportFileChecker checker;

    @TempDir
    Path folder;

    private final List<String> dataSourceCalls = new ArrayList<>();
    private final ByteArrayOutputStream printed = new ByteArrayOutputStream();

    @BeforeAll
    static void buildChecker() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        checker = new ImportFileChecker(validatorFactory.getValidator());
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    // A Proxy is an object made at run time for an interface. Every method call lands in the lambda, which records it
    // and fails, so any use of the database shows up.
    private DataSource recordingDataSource() {
        return (DataSource) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{DataSource.class},
                (proxy, method, args) -> {
                    dataSourceCalls.add(method.getName());
                    throw new AssertionError("the preflight touched the database: " + method.getName());
                });
    }

    private Path write(byte[] bytes) throws IOException {
        Path file = folder.resolve("import.json");
        Files.write(file, bytes);
        return file;
    }

    private ImportPreflight preflight(Path file, String sha256, String confirmTarget) {
        MockEnvironment environment = new MockEnvironment().withProperty("spring.datasource.url", URL);
        ImportSettings settings = new ImportSettings(file == null ? null : file.toString(), sha256, false, confirmTarget);
        return new ImportPreflight(settings, environment, checker, recordingDataSource(),
                new PrintStream(printed, true, StandardCharsets.UTF_8));
    }

    private String printed() {
        return printed.toString(StandardCharsets.UTF_8);
    }

    private void assertRefusedWithoutTouchingTheDatabase(ImportPreflight preflight, String expectedProblem) {
        ImportCheckException ex = assertThrows(ImportCheckException.class, preflight::check);

        assertTrue(ex.getMessage().contains(expectedProblem), ex.getMessage());
        assertEquals(List.of(), dataSourceCalls);
        assertTrue(printed().contains("Result:  REFUSED"), printed());
        for (String text : ImportFixtures.PRIVATE_TEXT) {
            assertFalse(printed().contains(text), "the report must not print \"" + text + "\"");
        }
    }

    static Stream<Arguments> brokenFiles() {
        return ImportFixtures.brokenVariants().entrySet().stream()
                .map(entry -> Arguments.of(entry.getKey(), entry.getValue()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("brokenFiles")
    void aBrokenFileStopsBeforeTheDatabase(String name, Consumer<ObjectNode> change) throws IOException {
        byte[] bytes = ImportFixtures.mutate(change);
        Path file = write(bytes);

        assertRefusedWithoutTouchingTheDatabase(preflight(file, ImportFileChecker.sha256(bytes), TARGET), "");
    }

    @Test
    void aWrongShaStopsBeforeTheDatabase() throws IOException {
        Path file = write(ImportFixtures.valid());

        assertRefusedWithoutTouchingTheDatabase(preflight(file, "f".repeat(64), TARGET), "SHA-256 doesn't match");
    }

    // The target is checked first, so even a good file isn't read when it doesn't match.
    @Test
    void aConfirmTargetMismatchStopsBeforeTheDatabase() throws IOException {
        byte[] bytes = ImportFixtures.valid();
        Path file = write(bytes);

        assertRefusedWithoutTouchingTheDatabase(preflight(file, ImportFileChecker.sha256(bytes),
                "localhost:5432/fitness"), "must match exactly");
        assertTrue(printed().contains("Target:  " + TARGET), printed());
        assertTrue(printed().contains("SHA-256: not checked"), printed());
    }

    @Test
    void aMissingConfirmTargetStopsBeforeTheDatabase() throws IOException {
        byte[] bytes = ImportFixtures.valid();

        assertRefusedWithoutTouchingTheDatabase(preflight(write(bytes), ImportFileChecker.sha256(bytes), null),
                "app.import.confirm-target is not set");
    }

    @Test
    void aMissingFileSettingStopsBeforeTheDatabase() {
        assertRefusedWithoutTouchingTheDatabase(preflight(null, "a".repeat(64), TARGET), "app.import.file is not set");
    }

    @Test
    void aFileThatDoesNotExistStopsBeforeTheDatabase() {
        assertRefusedWithoutTouchingTheDatabase(preflight(folder.resolve("missing.json"), "a".repeat(64), TARGET),
                "can't read app.import.file");
    }

    @Test
    void theResultIsOnlyAvailableAfterTheChecksRan() {
        ImportPreflight preflight = preflight(folder.resolve("missing.json"), "a".repeat(64), TARGET);

        assertThrows(IllegalStateException.class, preflight::result);
    }
}
