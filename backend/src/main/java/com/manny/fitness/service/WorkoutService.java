package com.manny.fitness.service;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.exception.InvalidFieldException;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.Workout;
import com.manny.fitness.repository.ProgramDayRepository;
import com.manny.fitness.repository.WorkoutRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class WorkoutService {

    private final WorkoutRepository repository;
    private final ProgramDayRepository programDayRepository;

    public WorkoutService(WorkoutRepository repository, ProgramDayRepository programDayRepository) {
        this.repository = repository;
        this.programDayRepository = programDayRepository;
    }

    // A workout that isn't linked to a planned day.
    @Transactional
    public Workout createWorkout(LocalDate workoutDate, String notes, List<ExerciseSetRequest> setRequests) {
        return createWorkout(workoutDate, null, notes, setRequests);
    }

    // Looking up the day and saving the workout happen in one transaction. An id that doesn't exist saves nothing.
    @Transactional
    public Workout createWorkout(LocalDate workoutDate, Long programDayId, String notes,
                                 List<ExerciseSetRequest> setRequests) {
        Workout workout = new Workout(workoutDate, notes);
        if (programDayId != null) {
            workout.setProgramDay(programDayRepository.findById(programDayId)
                    .orElseThrow(() -> new InvalidFieldException("programDayId", "does not exist")));
        }
        for (ExerciseSetRequest setRequest : setRequests) {
            ExerciseSet set = new ExerciseSet(setRequest.exerciseName(), setRequest.setNumber(), setRequest.reps(),
                    setRequest.weightLbs());
            set.setRepsLeft(setRequest.repsLeft());
            workout.addSet(set);
        }
        return repository.save(workout);
    }

    public List<Workout> getAllWorkouts() {
        return repository.findAllByOrderByWorkoutDateDescIdDesc();
    }

    public Optional<Workout> getWorkoutById(Long id) {
        return repository.findById(id);
    }

    public boolean deleteWorkout(Long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}
