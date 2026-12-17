package com.manny.fitness.controller;

import com.manny.fitness.dto.ClimbSessionRequest;
import com.manny.fitness.dto.ClimbSessionResponse;
import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.service.ClimbSessionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/climb-sessions")
public class ClimbSessionController {

    private final ClimbSessionService service;

    public ClimbSessionController(ClimbSessionService service) {
        this.service = service;
    }

    // 201 with the saved session (including the new ids). A rule broken in the body is a 400 from @Valid.
    @PostMapping
    public ResponseEntity<ClimbSessionResponse> create(@Valid @RequestBody ClimbSessionRequest request) {
        ClimbSession saved = service.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ClimbSessionResponse.from(saved));
    }

    // Both dates are required and inclusive. A missing or badly formatted date is already a 400 from Spring.
    // Only "from after to" is checked here. from == to is fine: that is a single day.
    @GetMapping
    public List<ClimbSessionResponse> list(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "from must not be after to");
        }
        return service.findInRange(from, to).stream().map(ClimbSessionResponse::from).toList();
    }

    // 204 when deleted, 404 when there is no session with that id.
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        if (service.delete(id)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
