package com.manny.fitness.controller;

import com.manny.fitness.dto.WeeklyCheckInRequest;
import com.manny.fitness.dto.WeeklyCheckInResponse;
import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.service.WeeklyCheckInService;
import com.manny.fitness.service.WeeklySummaryService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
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
    private final WeeklyCheckInService checkInService;

    public WeeklyCheckInController(WeeklySummaryService service, WeeklyCheckInService checkInService) {
        this.service = service;
        this.checkInService = checkInService;
    }

    // A missing or badly formatted weekStart is already a 400 from Spring. Only the Monday rule is checked here.
    @GetMapping("/weekly")
    public WeeklySummaryResponse getWeekly(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart) {
        requireMonday(weekStart);
        return service.getSummary(weekStart);
    }

    // Saves that week's check-in: 201 if it is new, 200 if an existing one was updated.
    // The path variable is a date, so "weekly" or "banana" there is a 400 from Spring, and so is a missing body.
    @PutMapping("/{weekStart}")
    public ResponseEntity<WeeklyCheckInResponse> save(
            @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @Valid @RequestBody WeeklyCheckInRequest request) {
        requireMonday(weekStart);
        WeeklyCheckInService.SavedCheckIn saved = checkInService.save(weekStart, request);
        HttpStatus status = saved.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(WeeklyCheckInResponse.from(saved.checkIn()));
    }

    // The one Monday rule, used by both GET and PUT.
    private static void requireMonday(LocalDate weekStart) {
        if (weekStart.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "weekStart must be a Monday");
        }
    }
}
