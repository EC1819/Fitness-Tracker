package com.manny.fitness.service;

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
// 2. Only WorkoutService names importWorkout, WorkoutSource.IMPORT or calls setSource. It reads the source files, so a
//    controller or tool that starts calling the import path makes this test fail.
class WorkoutSourceRulesTest {

    private static final Path MAIN = Path.of("src", "main", "java");
    private static final Path WORKOUT_SERVICE = MAIN.resolve(Path.of("com", "manny", "fitness", "service",
            "WorkoutService.java"));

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

    @Test
    void onlyWorkoutServiceUsesTheImportPath() {
        assertTrue(Files.isRegularFile(WORKOUT_SERVICE));
        assertEquals(List.of(WORKOUT_SERVICE), filesContaining("importWorkout("));
        assertEquals(List.of(WORKOUT_SERVICE), filesContaining("WorkoutSource.IMPORT"));
        assertEquals(List.of(WORKOUT_SERVICE), filesContaining(".setSource("));
    }
}
