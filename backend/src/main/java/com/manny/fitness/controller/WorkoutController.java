package com.manny.fitness.controller;

import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.dto.WorkoutResponse;
import com.manny.fitness.service.HistoryScope;
import com.manny.fitness.service.TrainingHistoryService;
import com.manny.fitness.service.WorkoutService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/workouts")
public class WorkoutController {

    private final WorkoutService service;
    private final TrainingHistoryService history;

    public WorkoutController(WorkoutService service, TrainingHistoryService history) {
        this.service = service;
        this.history = history;
    }

    // 201 for a new workout, 200 when this clientId was already saved. Both return the saved workout.
    @PostMapping
    public ResponseEntity<WorkoutResponse> createWorkout(@Valid @RequestBody WorkoutRequest request) {
        WorkoutService.SavedWorkout saved = service.createWorkout(request);
        HttpStatus status = saved.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(WorkoutResponse.from(saved.workout()));
    }

    // ?scope=current|all-time. No scope is all-time (every workout, as before); anything else is a 400.
    @GetMapping
    public List<WorkoutResponse> getAllWorkouts(@RequestParam(required = false) String scope) {
        return history.workouts(HistoryScope.parse(scope)).stream().map(WorkoutResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<WorkoutResponse> getWorkoutById(@PathVariable Long id) {
        return service.getWorkoutById(id)
                .map(workout -> ResponseEntity.ok(WorkoutResponse.from(workout)))
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteWorkout(@PathVariable Long id) {
        if (service.deleteWorkout(id)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
