package com.manny.fitness.controller;

import com.manny.fitness.dto.LastNoteRow;
import com.manny.fitness.dto.PinnedNoteRequest;
import com.manny.fitness.dto.PinnedNoteResponse;
import com.manny.fitness.service.ExerciseNoteService;
import com.manny.fitness.service.HistoryScope;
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

    // ?scope=current|all-time, the same rules as best-sets. Pinned notes below have no scope.
    @GetMapping("/last-notes")
    public List<LastNoteRow> lastNotes(@RequestParam(required = false) String scope) {
        return service.lastNotes(HistoryScope.parse(scope));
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
