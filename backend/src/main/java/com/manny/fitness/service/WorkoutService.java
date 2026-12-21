package com.manny.fitness.service;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.dto.WorkoutExerciseRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.dto.WorkoutSetRequest;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.ExerciseStatus;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.Workout;
import com.manny.fitness.model.WorkoutExercise;
import com.manny.fitness.model.WorkoutSource;
import com.manny.fitness.repository.ProgramDayRepository;
import com.manny.fitness.repository.WorkoutRepository;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

@Service
public class WorkoutService {

    // created tells the controller whether to answer 201 (new) or 200 (this clientId was already saved).
    public record SavedWorkout(Workout workout, boolean created) {
    }

    private final WorkoutRepository repository;
    private final ProgramDayRepository programDayRepository;
    private final TransactionTemplate transaction;
    private final Validator validator;

    public WorkoutService(WorkoutRepository repository, ProgramDayRepository programDayRepository,
                          TransactionTemplate transaction, Validator validator) {
        this.repository = repository;
        this.programDayRepository = programDayRepository;
        this.transaction = transaction;
        this.validator = validator;
    }

    // Every workout saved through the API is APP. WorkoutRequest has no source field, so a "source" in the JSON is
    // ignored (Spring Boot's Jackson setup skips unknown fields) and can't change that.
    public SavedWorkout createWorkout(WorkoutRequest request) {
        return save(request, WorkoutSource.APP, Map.of());
    }

    // INTERNAL ONLY: saves one workout of imported history as IMPORT. No controller or Claude tool may call it
    // (WorkoutSourceRulesTest checks that). The clientId is required, because it is what makes a second import of the
    // same workout return the saved one instead of adding a copy. The request gets the same rules as an app save:
    // the annotations that @Valid runs in the controller are run here by hand, then the same lookups as an app save.
    public SavedWorkout importWorkout(WorkoutRequest request) {
        return importWorkout(request, Map.of());
    }

    // The same, plus plannedNamesByPosition: for an exercise of imported history that replaced a planned one, the
    // planned exercise's name, keyed by the exercise's position. It is stored as planned_exercise_name with no planned
    // slot, because the plan of that time isn't in the app. Only this internal path can set that text:
    // WorkoutExerciseRequest has no field for it, so the API can't.
    public SavedWorkout importWorkout(WorkoutRequest request, Map<Integer, String> plannedNamesByPosition) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(plannedNamesByPosition, "plannedNamesByPosition");
        if (request.clientId() == null) {
            throw new InvalidFieldException("clientId", "must not be null");
        }
        Set<ConstraintViolation<WorkoutRequest>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        checkPlannedNames(request, plannedNamesByPosition);
        return save(request, WorkoutSource.IMPORT, plannedNamesByPosition);
    }

    // Each planned name must belong to an exercise of this request that has no planned slot, and fit the column.
    private static void checkPlannedNames(WorkoutRequest request, Map<Integer, String> plannedNamesByPosition) {
        for (Map.Entry<Integer, String> entry : plannedNamesByPosition.entrySet()) {
            int index = IntStream.range(0, request.exercises().size())
                    .filter(i -> Objects.equals(request.exercises().get(i).position(), entry.getKey()))
                    .findFirst()
                    .orElseThrow(() -> new InvalidFieldException("plannedExerciseName",
                            "position " + entry.getKey() + " has no exercise"));
            String field = "exercises[" + index + "].plannedExerciseName";
            String name = entry.getValue();
            if (name == null || name.isBlank()) {
                throw new InvalidFieldException(field, "must not be blank");
            }
            if (name.length() > 100) {
                throw new InvalidFieldException(field, "size must be between 0 and 100");
            }
            if (request.exercises().get(index).plannedExerciseId() != null) {
                throw new InvalidFieldException(field, "can't be sent together with plannedExerciseId");
            }
        }
    }

    // Not @Transactional on purpose. When two requests with the same clientId arrive at once, both can find nothing and
    // both insert. The UNIQUE constraint refuses the second one, and PostgreSQL then ignores everything else in that
    // transaction. So the insert has its own transaction, and reading the winner's workout happens in a new one.
    // An existing clientId returns the saved workout as it is, whatever its source.
    //
    // When the caller already has a transaction open (the history import runs every workout in one), the
    // TransactionTemplate joins it instead of starting its own (propagation REQUIRED, the default). Then nothing here is
    // committed until the caller commits, and a rollback by the caller undoes it all.
    private SavedWorkout save(WorkoutRequest request, WorkoutSource source, Map<Integer, String> plannedNames) {
        Optional<Workout> earlier = findByClientId(request.clientId());
        if (earlier.isPresent()) {
            return new SavedWorkout(earlier.get(), false);
        }
        try {
            return new SavedWorkout(transaction.execute(status -> insert(request, source, plannedNames)), true);
        } catch (DataIntegrityViolationException ex) {
            // Any other broken rule finds no workout here and stays an error.
            return findByClientId(request.clientId())
                    .map(winner -> new SavedWorkout(winner, false))
                    .orElseThrow(() -> ex);
        }
    }

    private Optional<Workout> findByClientId(UUID clientId) {
        if (clientId == null) {
            return Optional.empty();
        }
        return transaction.execute(status -> repository.findIdByClientId(clientId).flatMap(this::load));
    }

    // Looking up the plan and saving the workout happen in one transaction. A wrong id saves nothing.
    private Workout insert(WorkoutRequest request, WorkoutSource source, Map<Integer, String> plannedNames) {
        Workout workout = new Workout(request.workoutDate(), request.notes());
        workout.setClientId(request.clientId());
        workout.setSource(source);
        workout.setTimes(request.startedAt(), request.finishedAt());
        if (request.programDayId() != null) {
            workout.setProgramDay(programDayRepository.findById(request.programDayId())
                    .orElseThrow(() -> new InvalidFieldException("programDayId", "does not exist")));
        }
        if (request.exercises().isEmpty()) {
            addFlatSets(workout, request.sets());
        } else {
            addExercises(workout, request.exercises(), plannedNames);
        }
        return repository.save(workout);
    }

    // The old form: every new name starts an exercise, in the order the names first appear. The sets keep their order.
    private static void addFlatSets(Workout workout, List<ExerciseSetRequest> setRequests) {
        Map<String, WorkoutExercise> byName = new HashMap<>();
        for (ExerciseSetRequest setRequest : setRequests) {
            WorkoutExercise exercise = byName.get(setRequest.exerciseName());
            if (exercise == null) {
                exercise = new WorkoutExercise(byName.size() + 1, setRequest.exerciseName(), ExerciseStatus.DONE);
                byName.put(setRequest.exerciseName(), exercise);
                workout.addExercise(exercise);
            }
            addSet(workout, exercise, setRequest.setNumber(), setRequest.reps(), setRequest.weightLbs(),
                    setRequest.repsLeft());
        }
    }

    // The new form. The index is the place in the request, which the error message needs; saving goes by position.
    private static void addExercises(Workout workout, List<WorkoutExerciseRequest> requests,
                                     Map<Integer, String> plannedNames) {
        IntStream.range(0, requests.size()).boxed()
                .sorted(Comparator.comparing(index -> requests.get(index).position()))
                .forEach(index -> addExercise(workout, requests.get(index), index,
                        plannedNames.get(requests.get(index).position())));
    }

    // plannedName is only ever set by the import path; an app save always passes null.
    private static void addExercise(Workout workout, WorkoutExerciseRequest request, int index, String plannedName) {
        WorkoutExercise exercise = new WorkoutExercise(request.position(), request.exerciseName(), request.status());
        if (request.plannedExerciseId() != null) {
            exercise.fillSlot(findSlot(workout.getProgramDay(), request.plannedExerciseId())
                    .orElseThrow(() -> new InvalidFieldException("exercises[" + index + "].plannedExerciseId",
                            "does not belong to the planned day")));
        } else if (plannedName != null) {
            exercise.keepPlannedName(plannedName);
        }
        String note = request.note() == null || request.note().isBlank() ? null : request.note();
        exercise.describe(request.changeReason(), note, request.tags().stream().distinct().toList());
        workout.addExercise(exercise);

        for (WorkoutSetRequest set : request.sets()) {
            addSet(workout, exercise, set.setNumber(), set.reps(), set.weightLbs(), set.repsLeft());
        }
    }

    private static Optional<PlannedExercise> findSlot(ProgramDay day, Long plannedExerciseId) {
        if (day == null) {
            return Optional.empty();
        }
        return day.getExercises().stream().filter(planned -> planned.getId().equals(plannedExerciseId)).findFirst();
    }

    // Every set still gets the exercise's name, because best sets and the weekly report read it there.
    private static void addSet(Workout workout, WorkoutExercise exercise, Integer setNumber, Integer reps,
                               BigDecimal weightLbs, Integer repsLeft) {
        ExerciseSet set = new ExerciseSet(exercise.getExerciseName(), setNumber, reps, weightLbs);
        set.setRepsLeft(repsLeft);
        set.setWorkoutExercise(exercise);
        workout.addSet(set);
    }

    @Transactional(readOnly = true)
    public List<Workout> getAllWorkouts() {
        repository.findAllWithExercises();
        return repository.findAllByOrderByWorkoutDateDescIdDesc();
    }

    // Newest first, both dates included.
    @Transactional(readOnly = true)
    public List<Workout> findInRange(LocalDate from, LocalDate to) {
        repository.findInRangeWithExercises(from, to);
        return repository.findInRange(from, to);
    }

    @Transactional(readOnly = true)
    public Optional<Workout> getWorkoutById(Long id) {
        return load(id);
    }

    // Two queries that fill in the same object. See WorkoutRepository.
    private Optional<Workout> load(Long id) {
        repository.findByIdWithExercises(id);
        return repository.findById(id);
    }

    @Transactional
    public boolean deleteWorkout(Long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}
