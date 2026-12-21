package com.manny.fitness.importer;

import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.node.ObjectNode;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// The file checks, in memory, on small made-up files (see ImportFixtures). No Spring and no database: the Validator is
// built directly, with the same rules the app uses.
class ImportFileCheckerTest {

    private static ValidatorFactory validatorFactory;
    private static ImportFileChecker checker;

    @BeforeAll
    static void buildChecker() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        checker = new ImportFileChecker(validatorFactory.getValidator());
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    private static ImportFile check(byte[] bytes) {
        return checker.check(bytes, ImportFileChecker.sha256(bytes));
    }

    private static ImportCheckException refused(byte[] bytes) {
        return assertThrows(ImportCheckException.class, () -> check(bytes));
    }

    @Test
    void theValidFixturePassesAndKeepsEveryValueExactly() {
        ImportFile file = check(ImportFixtures.valid());

        assertEquals(3, file.workouts().size());
        ImportFile.ImportedWorkout first = file.workouts().get(0);
        assertEquals("synthetic-test:2026-01-05:push", first.importKey());
        assertEquals(LocalDate.of(2026, 1, 5), first.workoutDate());
        assertNotNull(first.startedAt());
        assertNull(first.finishedAt());
        assertEquals(new BigDecimal("27.5"), file.workouts().get(1).exercises().get(0).sets().get(1).weightLbs());
        assertEquals(Map.of(2, "Incline dumbbell press \u2014 test plan"), first.plannedNamesByPosition());
    }

    // Known answers: the RFC 9562 example (Python: uuid5(NAMESPACE_DNS, "python.org")) and the import namespace as
    // Python computes it.
    @Test
    void uuid5MatchesKnownValues() {
        UUID dns = UUID.fromString("6ba7b810-9dad-11d1-80b4-00c04fd430c8");
        assertEquals(UUID.fromString("886313e1-3b8a-5372-9b90-0c9aee199e5d"), ImportFileChecker.uuid5(dns, "python.org"));
        assertEquals(UUID.fromString("16328785-791b-5bf8-93d8-2c9f79c79f1c"), ImportFileChecker.IMPORT_NAMESPACE);
        assertEquals(UUID.fromString("334806b1-c447-5691-b94e-807439db2e74"),
                ImportFileChecker.uuid5(ImportFileChecker.IMPORT_NAMESPACE, "synthetic-test:2026-01-05:push"));
    }

    @Test
    void aWrongShaStopsWithBothValues() {
        byte[] bytes = ImportFixtures.valid();
        String wrong = "0".repeat(64);

        ImportCheckException ex = assertThrows(ImportCheckException.class, () -> checker.check(bytes, wrong));

        assertTrue(ex.getMessage().contains(wrong), ex.getMessage());
        assertTrue(ex.getMessage().contains(ImportFileChecker.sha256(bytes)), ex.getMessage());
    }

    // One changed byte changes the fingerprint, even when the JSON is still valid.
    @Test
    void aChangedFileStopsAtTheSha() {
        byte[] valid = ImportFixtures.valid();
        byte[] changed = new String(valid, StandardCharsets.UTF_8).replace("\"reps\": 8", "\"reps\": 9")
                .getBytes(StandardCharsets.UTF_8);

        ImportCheckException ex = assertThrows(ImportCheckException.class,
                () -> checker.check(changed, ImportFileChecker.sha256(valid)));

        assertTrue(ex.getMessage().startsWith("SHA-256 doesn't match"), ex.getMessage());
    }

    @Test
    void aMissingShaSettingStops() {
        ImportCheckException ex = assertThrows(ImportCheckException.class,
                () -> checker.check(ImportFixtures.valid(), null));

        assertTrue(ex.getMessage().contains("not set"), ex.getMessage());
    }

    static Stream<Arguments> brokenFiles() {
        Map<String, String> expectedProblem = Map.ofEntries(
                Map.entry("wrong format", "format must be"),
                Map.entry("wrong formatVersion", "formatVersion must be 1"),
                Map.entry("totals: wrong set count", "expected 13 sets, the data has 12"),
                Map.entry("totals: wrong workout count", "expected 4 workouts, the data has 3"),
                Map.entry("totals: wrong last date", "expected last date 2026-01-10"),
                Map.entry("totals: wrong distinct names", "expected 6 distinct exercise names, the data has 7"),
                Map.entry("duplicate importKey", "importKey appears more than once"),
                Map.entry("duplicate clientId", "appears more than once"),
                Map.entry("clientId not the UUIDv5 of its importKey", "clientId is not the UUIDv5 of its importKey"),
                Map.entry("source not IMPORT", "source must be IMPORT"),
                Map.entry("programDayId set", "programDayId must be null"),
                Map.entry("basis: PER_SIDE name without (per side)", "needs \"(per side)\""),
                Map.entry("basis: TOTAL name with (per arm)", "has \"(per arm)\" but weightBasis is TOTAL"),
                Map.entry("basis: BODYWEIGHT set above 0 lb", "BODYWEIGHT needs every set at 0 lb"),
                Map.entry("basis: NOT_ESTABLISHED without its note", "NOT_ESTABLISHED needs a note"),
                Map.entry("basis: unknown weightBasis", "weightBasis is not one of"),
                Map.entry("invalid set: 0 reps", "exercises[0].sets[0].reps must be greater than 0"),
                Map.entry("invalid set: negative weight", "exercises[0].sets[1].weightLbs must be greater than or equal to 0"),
                Map.entry("invalid set: 3 decimals", "exercises[0].sets[1].weightLbs numeric value out of bounds"),
                Map.entry("invalid set: negative repsLeft", "exercises[0].sets[1].repsLeft must be greater than or equal to 0"),
                Map.entry("exerciseName over 100 characters", "exerciseName is 101 characters, over 100"),
                Map.entry("replacesPlanned over 100 characters", "replacesPlanned is 101 characters, over 100"),
                Map.entry("status not DONE", "status must be DONE"),
                Map.entry("a change reason", "changeReason must be null"),
                Map.entry("a tag", "tags must be empty"),
                Map.entry("a blank note", "a blank note would be stored as null"),
                Map.entry("finished before it started", "finishedAt must not be before startedAt"),
                Map.entry("an unknown field", "a field this format doesn't have: 'weather'"),
                Map.entry("no sets", "needs a list of sets"));
        Map<String, Consumer<ObjectNode>> variants = ImportFixtures.brokenVariants();
        assertEquals(expectedProblem.keySet(), variants.keySet(), "every variant needs its expected problem");
        return variants.entrySet().stream()
                .map(entry -> Arguments.of(entry.getKey(), entry.getValue(), expectedProblem.get(entry.getKey())));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("brokenFiles")
    void aBrokenFileIsRefusedWithAClearProblem(String name, Consumer<ObjectNode> change, String expectedProblem) {
        ImportCheckException ex = refused(ImportFixtures.mutate(change));

        assertTrue(ex.getProblems().stream().anyMatch(problem -> problem.contains(expectedProblem)),
                name + " gave: " + ex.getProblems());
        for (String text : ImportFixtures.PRIVATE_TEXT) {
            assertFalse(ex.getMessage().contains(text), "the problem list must not quote \"" + text + "\"");
        }
    }

    @Test
    void notJsonAtAllIsRefused() {
        ImportCheckException ex = refused("not json".getBytes(StandardCharsets.UTF_8));

        assertTrue(ex.getMessage().startsWith("the file can't be read as this format"), ex.getMessage());
    }

    // A repeated key would let one value quietly hide another.
    @Test
    void aRepeatedKeyIsRefused() {
        byte[] valid = ImportFixtures.valid();
        byte[] repeated = new String(valid, StandardCharsets.UTF_8)
                .replaceFirst("\"formatVersion\": 1,", "\"formatVersion\": 1, \"formatVersion\": 1,")
                .getBytes(StandardCharsets.UTF_8);

        ImportCheckException ex = refused(repeated);

        assertTrue(ex.getMessage().startsWith("the file can't be read as this format"), ex.getMessage());
    }
}
