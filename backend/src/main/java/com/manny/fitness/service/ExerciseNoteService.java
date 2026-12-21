package com.manny.fitness.service;

import com.manny.fitness.dto.LastNoteRow;
import com.manny.fitness.dto.PinnedNoteRequest;
import com.manny.fitness.dto.PinnedNoteResponse;
import com.manny.fitness.repository.ExerciseNoteRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Pinned notes (standing cues) and the notes from the last time an exercise was done.
// Pinned notes are stored under ExerciseNames.key, so "Bench Press" and "bench  press" share one note.
@Service
public class ExerciseNoteService {

    private final ExerciseNoteRepository repository;

    public ExerciseNoteService(ExerciseNoteRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<LastNoteRow> lastNotes(HistoryScope scope) {
        return repository.findLastNotes(scope);
    }

    @Transactional(readOnly = true)
    public List<PinnedNoteResponse> pinnedNotes() {
        return repository.findPinnedNotes();
    }

    @Transactional
    public PinnedNoteResponse pin(PinnedNoteRequest request) {
        return repository.savePinnedNote(ExerciseNames.key(request.exerciseName()), request.exerciseName(),
                request.note());
    }

    @Transactional
    public boolean unpin(String exerciseName) {
        return repository.deletePinnedNote(ExerciseNames.key(exerciseName));
    }
}
