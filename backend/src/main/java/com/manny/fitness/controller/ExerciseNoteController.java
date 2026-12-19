package com.manny.fitness.controller;

import com.manny.fitness.dto.LastNoteRow;
import com.manny.fitness.dto.PinnedNoteRequest;
import com.manny.fitness.dto.PinnedNoteResponse;
import com.manny.fitness.service.ExerciseNoteService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/exercises")
public class ExerciseNoteController {

    private final ExerciseNoteService service;

    public ExerciseNoteController(ExerciseNoteService service) {
        this.service = service;
    }

    @GetMapping("/last-notes")
    public List<LastNoteRow> lastNotes() {
        return service.lastNotes();
    }

    @GetMapping("/pinned-notes")
    public List<PinnedNoteResponse> pinnedNotes() {
        return service.pinnedNotes();
    }

    // Creates or replaces. Always 200: the caller doesn't need to know which of the two happened.
    @PutMapping("/pinned-notes")
    public PinnedNoteResponse pin(@Valid @RequestBody PinnedNoteRequest request) {
        return service.pin(request);
    }

    // The name is a query parameter, because a name in the path could contain a slash.
    @DeleteMapping("/pinned-notes")
    public ResponseEntity<Void> unpin(@RequestParam String exerciseName) {
        if (service.unpin(exerciseName)) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.notFound().build();
    }
}
