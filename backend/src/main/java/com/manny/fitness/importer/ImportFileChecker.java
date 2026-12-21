package com.manny.fitness.importer;

import com.manny.fitness.importer.ImportFile.ImportedExercise;
import com.manny.fitness.importer.ImportFile.ImportedSet;
import com.manny.fitness.importer.ImportFile.ImportedWorkout;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import tools.jackson.core.JacksonException;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.core.TokenStreamLocation;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.exc.UnrecognizedPropertyException;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

// Checks the import file in memory, before anything touches a database. Plain Java with no Spring, so a unit test can
// run it on small made-up files. check() returns the file only when every rule holds; otherwise it throws one
// ImportCheckException listing every problem it found. It never changes a value.
//
// The problem lines name workouts by importKey and exercises by position, never by note or log text.
public class ImportFileChecker {

    public static final String FORMAT = "fitness-tracker-history-import";
    public static final int FORMAT_VERSION = 1;

    // How the file's clientIds were made: uuid5(uuid5(NAMESPACE_URL, NAMESPACE_NAME), importKey).
    // NAMESPACE_URL is the standard namespace for URLs from RFC 9562 (Python's uuid.NAMESPACE_URL).
    static final UUID NAMESPACE_URL = UUID.fromString("6ba7b811-9dad-11d1-80b4-00c04fd430c8");
    static final String NAMESPACE_NAME = "https://github.com/EC1819/Fitness-Tracker/import/training-log-2026";
    static final UUID IMPORT_NAMESPACE = uuid5(NAMESPACE_URL, NAMESPACE_NAME);

    private static final Set<String> WEIGHT_BASES =
            Set.of("TOTAL", "PER_SIDE", "PER_ARM", "PER_DUMBBELL", "BODYWEIGHT", "NOT_ESTABLISHED");

    // The basis that each name marker stands for. A name with a marker must have that basis, and the other way round,
    // so the basis can be read back from the stored name.
    private static final Map<String, String> MARKER_BY_BASIS =
            Map.of("PER_SIDE", "(per side)", "PER_ARM", "(per arm)", "PER_DUMBBELL", "(per hand)");

    // A NOT_ESTABLISHED exercise must say in its note that the log doesn't tell per side from total.
    private static final String NOT_ESTABLISHED_NOTE = "per side or total";

    private static final int MAX_NAME_LENGTH = 100;

    // Strict reading: a field the records don't have, a repeated key, a number written as text or 8.0 for a whole
    // number, and anything after the JSON all fail instead of being quietly accepted. Weights are read straight into
    // BigDecimal, so 42.5 stays exactly 42.5.
    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();

    private final Validator validator;

    // The Validator runs the app's own rules (the annotations on WorkoutRequest and the records inside it) on the exact
    // request each workout becomes, so "valid" here means what importWorkout will accept.
    public ImportFileChecker(Validator validator) {
        this.validator = Objects.requireNonNull(validator, "validator");
    }

    public ImportFile check(byte[] bytes, String expectedSha256) {
        Objects.requireNonNull(bytes, "bytes");
        String actual = sha256(bytes);
        String expected = expectedSha256 == null ? "" : expectedSha256.strip().toLowerCase(Locale.ROOT);
        if (!actual.equals(expected)) {
            throw new ImportCheckException("SHA-256 doesn't match. Expected (app.import.expected-sha256): "
                    + (expected.isEmpty() ? "not set" : expected) + ". File: " + actual + ".");
        }

        ImportFile file = read(bytes);
        stopIfAny(formatProblems(file));
        stopIfAny(shapeProblems(file));

        List<String> problems = new ArrayList<>();
        problems.addAll(totalProblems(file));
        problems.addAll(idProblems(file));
        for (ImportedWorkout workout : file.workouts()) {
            problems.addAll(workoutProblems(workout));
        }
        stopIfAny(problems);
        return file;
    }

    public static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("this Java has no SHA-256", ex);
        }
    }

    // A name-based UUID, version 5 (RFC 9562): the SHA-1 of the namespace's 16 bytes and the name's UTF-8 bytes, cut
    // to 16 bytes, with the version and variant bits set. Java only has version 3 (MD5) built in.
    static UUID uuid5(UUID namespace, String name) {
        try {
            MessageDigest sha1 = MessageDigest.getInstance("SHA-1");
            sha1.update(ByteBuffer.allocate(16)
                    .putLong(namespace.getMostSignificantBits())
                    .putLong(namespace.getLeastSignificantBits())
                    .array());
            sha1.update(name.getBytes(StandardCharsets.UTF_8));
            byte[] hash = sha1.digest();
            hash[6] = (byte) ((hash[6] & 0x0f) | 0x50); // version 5
            hash[8] = (byte) ((hash[8] & 0x3f) | 0x80); // the RFC variant
            ByteBuffer bytes = ByteBuffer.wrap(hash, 0, 16);
            return new UUID(bytes.getLong(), bytes.getLong());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("this Java has no SHA-1", ex);
        }
    }

    private static ImportFile read(byte[] bytes) {
        try {
            ImportFile file = MAPPER.readValue(bytes, ImportFile.class);
            if (file == null) {
                throw new ImportCheckException("the file is empty JSON (null)");
            }
            return file;
        } catch (UnrecognizedPropertyException ex) {
            throw new ImportCheckException("the file has a field this format doesn't have: '" + ex.getPropertyName()
                    + "'" + where(ex));
        } catch (JacksonException ex) {
            // Only the kind of error and where it is: Jackson's own message can quote values from the file.
            throw new ImportCheckException("the file can't be read as this format (" + ex.getClass().getSimpleName()
                    + ")" + where(ex));
        }
    }

    private static String where(JacksonException ex) {
        TokenStreamLocation location = ex.getLocation();
        if (location == null || location.getLineNr() < 0) {
            return "";
        }
        return " at line " + location.getLineNr() + ", column " + location.getColumnNr();
    }

    private static void stopIfAny(List<String> problems) {
        if (!problems.isEmpty()) {
            throw new ImportCheckException(problems);
        }
    }

    private static List<String> formatProblems(ImportFile file) {
        List<String> problems = new ArrayList<>();
        if (!FORMAT.equals(file.format())) {
            problems.add("format must be \"" + FORMAT + "\"");
        }
        if (!Objects.equals(file.formatVersion(), FORMAT_VERSION)) {
            problems.add("formatVersion must be " + FORMAT_VERSION + ", but is " + file.formatVersion());
        }
        return problems;
    }

    // Every field the later checks and the import need is there. Anything missing stops here, so the rest can rely on it.
    private static List<String> shapeProblems(ImportFile file) {
        List<String> problems = new ArrayList<>();
        ImportFile.Expected expected = file.expected();
        if (expected == null || expected.workouts() == null || expected.exerciseEntries() == null
                || expected.sets() == null || expected.distinctExerciseNames() == null
                || expected.firstDate() == null || expected.lastDate() == null) {
            problems.add("the \"expected\" block must have workouts, exerciseEntries, sets, distinctExerciseNames, "
                    + "firstDate and lastDate");
        }
        if (file.workouts() == null || file.workouts().isEmpty()) {
            problems.add("the file has no workouts");
            return problems;
        }
        for (int w = 0; w < file.workouts().size(); w++) {
            ImportedWorkout workout = file.workouts().get(w);
            String label = "workout " + (w + 1);
            if (workout == null) {
                problems.add(label + " is null");
                continue;
            }
            if (workout.importKey() == null || workout.importKey().isBlank()) {
                problems.add(label + " has no importKey");
            } else {
                label = "workout " + workout.importKey();
            }
            if (workout.clientId() == null) {
                problems.add(label + " has no clientId");
            }
            if (workout.workoutDate() == null) {
                problems.add(label + " has no workoutDate");
            }
            if (workout.exercises() == null || workout.exercises().isEmpty()) {
                problems.add(label + " has no exercises");
                continue;
            }
            for (int e = 0; e < workout.exercises().size(); e++) {
                ImportedExercise exercise = workout.exercises().get(e);
                String exerciseLabel = label + ", exercise " + (e + 1);
                if (exercise == null) {
                    problems.add(exerciseLabel + " is null");
                    continue;
                }
                if (exercise.position() == null) {
                    problems.add(exerciseLabel + " has no position");
                }
                if (exercise.exerciseName() == null) {
                    problems.add(exerciseLabel + " has no exerciseName");
                }
                if (exercise.weightBasis() == null) {
                    problems.add(exerciseLabel + " has no weightBasis");
                }
                if (exercise.tags() == null) {
                    problems.add(exerciseLabel + " has no tags list");
                }
                if (exercise.sets() == null || exercise.sets().isEmpty() || exercise.sets().contains(null)) {
                    problems.add(exerciseLabel + " needs a list of sets with no null entries");
                }
            }
        }
        return problems;
    }

    // The totals counted from the data must equal the ones the file states.
    private static List<String> totalProblems(ImportFile file) {
        ImportFile.Expected expected = file.expected();
        List<ImportedWorkout> workouts = file.workouts();
        int entries = workouts.stream().mapToInt(workout -> workout.exercises().size()).sum();
        int sets = workouts.stream().mapToInt(ImportedWorkout::setCount).sum();
        long names = workouts.stream().flatMap(workout -> workout.exercises().stream())
                .map(ImportedExercise::exerciseName).distinct().count();
        LocalDate first = workouts.stream().map(ImportedWorkout::workoutDate).min(Comparator.naturalOrder()).orElseThrow();
        LocalDate last = workouts.stream().map(ImportedWorkout::workoutDate).max(Comparator.naturalOrder()).orElseThrow();

        List<String> problems = new ArrayList<>();
        compare(problems, "workouts", expected.workouts(), workouts.size());
        compare(problems, "exercise entries", expected.exerciseEntries(), entries);
        compare(problems, "sets", expected.sets(), sets);
        compare(problems, "distinct exercise names", expected.distinctExerciseNames(), names);
        if (!expected.firstDate().equals(first)) {
            problems.add("totals: expected first date " + expected.firstDate() + ", the data starts " + first);
        }
        if (!expected.lastDate().equals(last)) {
            problems.add("totals: expected last date " + expected.lastDate() + ", the data ends " + last);
        }
        return problems;
    }

    private static void compare(List<String> problems, String what, long expected, long counted) {
        if (expected != counted) {
            problems.add("totals: expected " + expected + " " + what + ", the data has " + counted);
        }
    }

    // importKeys and clientIds are unique, each clientId is the UUIDv5 of its importKey, and every source is IMPORT.
    private static List<String> idProblems(ImportFile file) {
        List<String> problems = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        Set<UUID> clientIds = new HashSet<>();
        for (ImportedWorkout workout : file.workouts()) {
            String label = "workout " + workout.importKey();
            if (!keys.add(workout.importKey())) {
                problems.add(label + ": importKey appears more than once");
            }
            if (!clientIds.add(workout.clientId())) {
                problems.add(label + ": clientId " + workout.clientId() + " appears more than once");
            }
            if (!uuid5(IMPORT_NAMESPACE, workout.importKey()).equals(workout.clientId())) {
                problems.add(label + ": clientId is not the UUIDv5 of its importKey");
            }
            if (!"IMPORT".equals(workout.source())) {
                problems.add(label + ": source must be IMPORT");
            }
        }
        return problems;
    }

    private List<String> workoutProblems(ImportedWorkout workout) {
        String label = "workout " + workout.importKey();
        List<String> problems = new ArrayList<>();
        if (workout.programDayId() != null) {
            problems.add(label + ": programDayId must be null (the plan of that time isn't in the app)");
        }
        boolean allDone = true;
        for (ImportedExercise exercise : workout.exercises()) {
            String exerciseLabel = label + ", exercise at position " + exercise.position();
            if (!"DONE".equals(exercise.status())) {
                problems.add(exerciseLabel + ": status must be DONE");
                allDone = false;
            }
            problems.addAll(storedValueProblems(exerciseLabel, exercise));
            problems.addAll(basisProblems(exerciseLabel, exercise));
        }
        // The app's own rules, on the exact request this workout becomes. Messages are the rules' own text, like
        // "must be greater than 0", and the path names the field, so no value from the file is printed.
        if (allDone) {
            for (ConstraintViolation<?> violation : validator.validate(workout.toRequest())) {
                problems.add(label + ": " + violation.getPropertyPath() + " " + violation.getMessage());
            }
        }
        return problems;
    }

    // Values that the import must store exactly as they are. Anything it would change or drop stops the run instead.
    private static List<String> storedValueProblems(String label, ImportedExercise exercise) {
        List<String> problems = new ArrayList<>();
        if (exercise.changeReason() != null) {
            problems.add(label + ": changeReason must be null (no change reason is imported)");
        }
        if (!exercise.tags().isEmpty()) {
            problems.add(label + ": tags must be empty");
        }
        if (exercise.note() != null && exercise.note().isBlank()) {
            problems.add(label + ": note is blank, and a blank note would be stored as null");
        }
        String planned = exercise.replacesPlanned();
        if (planned != null && planned.isBlank()) {
            problems.add(label + ": replacesPlanned must be null or text");
        }
        if (planned != null && planned.length() > MAX_NAME_LENGTH) {
            problems.add(label + ": replacesPlanned is " + planned.length() + " characters, over " + MAX_NAME_LENGTH);
        }
        if (exercise.exerciseName().length() > MAX_NAME_LENGTH) {
            problems.add(label + ": exerciseName is " + exercise.exerciseName().length() + " characters, over "
                    + MAX_NAME_LENGTH);
        }
        return problems;
    }

    // weightBasis isn't stored, so it must be readable from what is: the name's marker, 0-lb sets, or the note.
    private static List<String> basisProblems(String label, ImportedExercise exercise) {
        List<String> problems = new ArrayList<>();
        String basis = exercise.weightBasis();
        String name = exercise.exerciseName();
        if (!WEIGHT_BASES.contains(basis)) {
            problems.add(label + ": weightBasis is not one of " + String.join(", ", WEIGHT_BASES.stream().sorted().toList()));
            return problems;
        }
        String marker = MARKER_BY_BASIS.get(basis);
        if (marker != null && !name.contains(marker)) {
            problems.add(label + ": weightBasis " + basis + " needs \"" + marker + "\" in the exercise name");
        }
        MARKER_BY_BASIS.forEach((otherBasis, otherMarker) -> {
            if (!otherBasis.equals(basis) && name.contains(otherMarker)) {
                problems.add(label + ": the exercise name has \"" + otherMarker + "\" but weightBasis is " + basis);
            }
        });
        if ("BODYWEIGHT".equals(basis)) {
            boolean allZero = exercise.sets().stream().map(ImportedSet::weightLbs)
                    .allMatch(weight -> weight != null && weight.compareTo(BigDecimal.ZERO) == 0);
            if (!allZero) {
                problems.add(label + ": weightBasis BODYWEIGHT needs every set at 0 lb");
            }
        }
        if ("NOT_ESTABLISHED".equals(basis)) {
            String note = exercise.note();
            if (note == null || !note.toLowerCase(Locale.ROOT).contains(NOT_ESTABLISHED_NOTE)) {
                problems.add(label + ": weightBasis NOT_ESTABLISHED needs a note saying the log doesn't tell \""
                        + NOT_ESTABLISHED_NOTE + "\"");
            }
        }
        return problems;
    }
}
