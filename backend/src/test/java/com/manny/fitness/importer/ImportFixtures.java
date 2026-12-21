package com.manny.fitness.importer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

// Small made-up import files for the tests, never the real one. history-import/valid.json is a correct file with 3
// workouts, 7 exercise entries and 12 sets, made with the same UUIDv5 rule as the real file. Each broken variant below
// is that file with exactly one thing changed, so a test shows which rule catches which mistake.
final class ImportFixtures {

    static final String VALID = "/history-import/valid.json";

    // Text from the fixture that the report and the logs must never print.
    static final String[] PRIVATE_TEXT = {"Synthetic note", "synthetic log line", "Recorded as 40x8",
            "Synthetic workout one", "Synthetic workout three", "Paused squat", "Back squat"};

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private ImportFixtures() {
    }

    static byte[] valid() {
        try (InputStream in = ImportFixtures.class.getResourceAsStream(VALID)) {
            if (in == null) {
                throw new IllegalStateException(VALID + " is missing");
            }
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    // The valid file with one change made to its JSON tree.
    static byte[] mutate(Consumer<ObjectNode> change) {
        ObjectNode root = (ObjectNode) MAPPER.readTree(valid());
        change.accept(root);
        return MAPPER.writeValueAsBytes(root);
    }

    static ObjectNode workout(ObjectNode root, int index) {
        return (ObjectNode) root.get("workouts").get(index);
    }

    static ObjectNode exercise(ObjectNode root, int workout, int index) {
        return (ObjectNode) workout(root, workout).get("exercises").get(index);
    }

    static ObjectNode set(ObjectNode root, int workout, int exercise, int index) {
        return (ObjectNode) exercise(root, workout, exercise).get("sets").get(index);
    }

    // Every way of breaking the file that the checker must catch, with a short name for the test report. In the
    // fixture: workout 0 exercise 0 is "Bench press" (TOTAL), workout 0 exercise 1 is PER_SIDE, workout 0 exercise 2 is
    // BODYWEIGHT, workout 1 exercise 0 is PER_ARM, workout 1 exercise 1 is NOT_ESTABLISHED.
    static Map<String, Consumer<ObjectNode>> brokenVariants() {
        Map<String, Consumer<ObjectNode>> variants = new LinkedHashMap<>();
        variants.put("wrong format", root -> root.put("format", "some-other-format"));
        variants.put("wrong formatVersion", root -> root.put("formatVersion", 2));
        variants.put("totals: wrong set count", root -> ((ObjectNode) root.get("expected")).put("sets", 13));
        variants.put("totals: wrong workout count", root -> ((ObjectNode) root.get("expected")).put("workouts", 4));
        variants.put("totals: wrong last date",
                root -> ((ObjectNode) root.get("expected")).put("lastDate", "2026-01-10"));
        variants.put("totals: wrong distinct names",
                root -> ((ObjectNode) root.get("expected")).put("distinctExerciseNames", 6));
        variants.put("duplicate importKey",
                root -> workout(root, 1).put("importKey", workout(root, 0).get("importKey").asString()));
        variants.put("duplicate clientId",
                root -> workout(root, 1).put("clientId", workout(root, 0).get("clientId").asString()));
        variants.put("clientId not the UUIDv5 of its importKey",
                root -> workout(root, 0).put("clientId", UUID.fromString("00000000-0000-4000-8000-000000000001").toString()));
        variants.put("source not IMPORT", root -> workout(root, 0).put("source", "APP"));
        variants.put("programDayId set", root -> workout(root, 0).put("programDayId", 5));
        variants.put("basis: PER_SIDE name without (per side)",
                root -> exercise(root, 0, 1).put("exerciseName", "Incline press"));
        variants.put("basis: TOTAL name with (per arm)",
                root -> exercise(root, 0, 0).put("exerciseName", "Bench press (per arm)"));
        variants.put("basis: BODYWEIGHT set above 0 lb", root -> set(root, 0, 2, 1).put("weightLbs", 10));
        variants.put("basis: NOT_ESTABLISHED without its note", root -> exercise(root, 1, 1).putNull("note"));
        variants.put("basis: unknown weightBasis", root -> exercise(root, 0, 0).put("weightBasis", "PER_LEG"));
        variants.put("invalid set: 0 reps", root -> set(root, 0, 0, 0).put("reps", 0));
        variants.put("invalid set: negative weight", root -> set(root, 0, 0, 1).put("weightLbs", -5));
        variants.put("invalid set: 3 decimals", root -> set(root, 0, 0, 1).put("weightLbs", 155.125));
        variants.put("invalid set: negative repsLeft", root -> set(root, 0, 0, 1).put("repsLeft", -1));
        variants.put("exerciseName over 100 characters",
                root -> exercise(root, 0, 0).put("exerciseName", "x".repeat(101)));
        variants.put("replacesPlanned over 100 characters",
                root -> exercise(root, 0, 1).put("replacesPlanned", "y".repeat(101)));
        variants.put("status not DONE", root -> exercise(root, 0, 0).put("status", "SKIPPED"));
        variants.put("a change reason", root -> exercise(root, 0, 0).put("changeReason", "PAIN"));
        variants.put("a tag", root -> ((ArrayNode) exercise(root, 0, 0).get("tags")).add("belt"));
        variants.put("a blank note", root -> exercise(root, 0, 0).put("note", "   "));
        variants.put("finished before it started",
                root -> workout(root, 1).put("finishedAt", "2026-01-07T18:00:00-05:00"));
        variants.put("an unknown field", root -> workout(root, 0).put("weather", "sunny"));
        variants.put("no sets", root -> exercise(root, 0, 0).set("sets", MAPPER.createArrayNode()));
        return variants;
    }

    static JsonNode tree(byte[] bytes) {
        return MAPPER.readTree(bytes);
    }
}
