package com.manny.fitness.controller;

import com.manny.fitness.dto.PlanChangeResponse;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProgramDayResponse;
import com.manny.fitness.service.ProgramService;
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

    public ProgramController(ProgramService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProgramDayResponse> getProgram() {
        return service.getProgram().stream().map(ProgramDayResponse::from).toList();
    }

    @GetMapping("/today")
    public ResponseEntity<ProgramDayResponse> getToday(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.getDayFor(date)
                .map(day -> ResponseEntity.ok(ProgramDayResponse.from(day)))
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
