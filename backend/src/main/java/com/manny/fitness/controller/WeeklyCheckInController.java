package com.manny.fitness.controller;

import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.service.WeeklySummaryService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.DayOfWeek;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/check-ins")
public class WeeklyCheckInController {

    private final WeeklySummaryService service;

    public WeeklyCheckInController(WeeklySummaryService service) {
        this.service = service;
    }

    // A missing or badly formatted weekStart is already a 400 from Spring. Only the Monday rule is checked here.
    @GetMapping("/weekly")
    public WeeklySummaryResponse getWeekly(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
        if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "weekStart must be a Monday");
        }
        return service.getSummary(weekStart);
    }
}
