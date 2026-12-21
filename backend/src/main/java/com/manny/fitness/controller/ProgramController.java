package com.manny.fitness.controller;

import com.manny.fitness.dto.PlanChangeResponse;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProgramDayResponse;
import com.manny.fitness.dto.ProgramTodayResponse;
import com.manny.fitness.service.ProgramService;
import com.manny.fitness.service.TrainingHistoryService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/program")
public class ProgramController {

    private final ProgramService service;
    private final TrainingHistoryService history;

    public ProgramController(ProgramService service, TrainingHistoryService history) {
        this.service = service;
        this.history = history;
    }

    @GetMapping
    public List<ProgramDayResponse> getProgram() {
        return service.getProgram().stream().map(ProgramDayResponse::from).toList();
    }

    // The planned day for that date's weekday, and whether it's done on that date. 404 when nothing is planned.
    @GetMapping("/today")
    public ResponseEntity<ProgramTodayResponse> getToday(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.getDayFor(date)
                .map(day -> ResponseEntity.ok(ProgramTodayResponse.from(day, history.isDone(date, day))))
                .orElse(ResponseEntity.notFound().build());
    }

    @PutMapping("/days/{dayOfWeek}")
    public ResponseEntity<ProgramDayResponse> replaceDay(@PathVariable int dayOfWeek,
                                                         @Valid @RequestBody ProgramDayRequest request) {
        if (dayOfWeek < 1 || dayOfWeek > 7) {
            return ResponseEntity.badRequest().build();
        }
        ProgramService.SavedDay saved = service.replaceDay(dayOfWeek, request);
        HttpStatus status = saved.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(ProgramDayResponse.from(saved.day()));
    }

    @GetMapping("/changes")
    public List<PlanChangeResponse> getChanges() {
        return service.getChanges().stream().map(PlanChangeResponse::from).toList();
    }
}
