package com.manny.fitness.service;

import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.Workout;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// Reads the logged training through the current-training rule (CurrentTraining).
//
// Why not in WorkoutService: the one-time import program builds WorkoutService on its own, without the plan settings
// (see HistoryImportApplication). If WorkoutService needed CurrentTraining, that program could no longer start.
@Service
public class TrainingHistoryService {

    private final WorkoutService workoutService;
    private final ClimbSessionService climbSessionService;
    private final CurrentTraining currentTraining;

    public TrainingHistoryService(WorkoutService workoutService, ClimbSessionService climbSessionService,
                                  CurrentTraining currentTraining) {
        this.workoutService = workoutService;
        this.climbSessionService = climbSessionService;
        this.currentTraining = currentTraining;
    }

    // Newest first, like GET /api/workouts always was. ALL_TIME is every workout.
    @Transactional(readOnly = true)
    public List<Workout> workouts(HistoryScope scope) {
        List<Workout> all = workoutService.getAllWorkouts();
        if (scope == HistoryScope.ALL_TIME) {
            return all;
        }
        return all.stream().filter(currentTraining::isCurrent).toList();
    }

    // Whether the planned session of that date is done. Used by get_today and GET /api/program/today.
    // LIFT: a current-training workout on that date is linked to this day (the weekly report's rule), so an imported
    // workout or an app workout from before the plan start date never makes it done.
    // CLIMB: a climbing session was logged that date (unchanged). REST: null, there is nothing to do.
    @Transactional(readOnly = true)
    public Boolean isDone(LocalDate date, ProgramDay day) {
        return switch (day.getSessionType()) {
            case LIFT -> workoutService.findInRange(date, date).stream()
                    .anyMatch(workout -> currentTraining.isCurrent(workout) && isLinkedTo(workout, day));
            case CLIMB -> !climbSessionService.findInRange(date, date).isEmpty();
            case REST -> null;
        };
    }

    private static boolean isLinkedTo(Workout workout, ProgramDay day) {
        return workout.getProgramDay() != null && workout.getProgramDay().getId().equals(day.getId());
    }
}
