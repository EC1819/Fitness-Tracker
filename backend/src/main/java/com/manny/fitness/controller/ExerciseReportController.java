package com.manny.fitness.controller;

import com.manny.fitness.dto.BestSetRow;
import com.manny.fitness.service.ExerciseReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Read-only. Returns 200 with one row per exercise ever logged, or [] when no sets are logged.
@RestController
@RequestMapping("/api/exercises")
public class ExerciseReportController {

    private final ExerciseReportService service;

    public ExerciseReportController(ExerciseReportService service) {
        this.service = service;
    }

    @GetMapping("/best-sets")
    public List<BestSetRow> bestSets() {
        return service.bestSets();
    }
}
