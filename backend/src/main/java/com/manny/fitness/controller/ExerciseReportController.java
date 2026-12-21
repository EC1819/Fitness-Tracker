package com.manny.fitness.controller;

import com.manny.fitness.dto.BestSetRow;
import com.manny.fitness.service.ExerciseReportService;
import com.manny.fitness.service.HistoryScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Read-only. Returns 200 with one row per exercise logged in the scope, or [] when there are none.
// ?scope=current|all-time; no scope is all-time; anything else is 400 {"scope": "must be current or all-time"}.
@RestController
@RequestMapping("/api/exercises")
public class ExerciseReportController {

    private final ExerciseReportService service;

    public ExerciseReportController(ExerciseReportService service) {
        this.service = service;
    }

    @GetMapping("/best-sets")
    public List<BestSetRow> bestSets(@RequestParam(required = false) String scope) {
        return service.bestSets(HistoryScope.parse(scope));
    }
}
