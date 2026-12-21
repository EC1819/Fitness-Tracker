package com.manny.fitness.service;

import com.manny.fitness.dto.WorkoutExerciseRequest;
import com.manny.fitness.dto.WorkoutRequest;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// No endpoint and no Claude tool can create an IMPORT workout. Two rules make that true, and this test keeps them true:
// 1. The request the API reads has no source field (a "source" in the JSON is skipped, see WorkoutApiTest).
// 2. Only WorkoutService names WorkoutSource.IMPORT or calls setSource, and only WorkoutService and the history import
//    runner (HistoryImporter, a separate program) name importWorkout. It reads the source files, so a controller or
//    tool that starts calling the import path makes this test fail.
class WorkoutSourceRulesTest {

    private static final Path MAIN = Path.of("src", "main", "java");
    private static final Path WORKOUT_SERVICE = MAIN.resolve(Path.of("com", "manny", "fitness", "service",
            "WorkoutService.java"));
    private static final Path HISTORY_IMPORTER = MAIN.resolve(Path.of("com", "manny", "fitness", "importer",
            "HistoryImporter.java"));

    private static List<Path> mainSources() {
        assertTrue(Files.isDirectory(MAIN), "run from the backend folder, so " + MAIN + " exists");
        try (Stream<Path> files = Files.walk(MAIN)) {
            return files.filter(file -> file.toString().endsWith(".java")).toList();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static List<Path> filesContaining(String text) {
        return mainSources().stream().filter(file -> {
            try {
                return Files.readString(file).contains(text);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
        }).toList();
    }

    @Test
    void theApiRequestHasNoSourceField() {
        assertFalse(Arrays.stream(WorkoutRequest.class.getRecordComponents())
                .anyMatch(component -> component.getName().equalsIgnoreCase("source")));
    }

    // A planned exercise name without a slot is import-only too: the API's exercise has no field for it.
    @Test
    void theApiExerciseHasNoPlannedNameField() {
        assertFalse(Arrays.stream(WorkoutExerciseRequest.class.getRecordComponents())
                .map(component -> component.getName().toLowerCase())
                .anyMatch(name -> name.equals("plannedexercisename") || name.equals("replacesplanned")));
    }

    // importWorkout is defined in WorkoutService and called only by the one-time history import runner, which runs as
    // its own program (HistoryImportApplication, profile "import") and never in the web app.
    @Test
    void onlyWorkoutServiceAndTheHistoryImporterUseTheImportPath() {
        assertTrue(Files.isRegularFile(WORKOUT_SERVICE));
        assertTrue(Files.isRegularFile(HISTORY_IMPORTER));
        assertEquals(List.of(HISTORY_IMPORTER, WORKOUT_SERVICE), sorted(filesContaining("importWorkout(")));
        assertEquals(List.of(WORKOUT_SERVICE), filesContaining("WorkoutSource.IMPORT"));
        assertEquals(List.of(WORKOUT_SERVICE), filesContaining(".setSource("));
        assertEquals(List.of(WORKOUT_SERVICE), filesContaining(".keepPlannedName("));
    }

    private static List<Path> sorted(List<Path> files) {
        return files.stream().sorted().toList();
    }
}
