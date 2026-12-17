package com.manny.fitness.service;

import com.manny.fitness.dto.ClimbRequest;
import com.manny.fitness.dto.ClimbSessionRequest;
import com.manny.fitness.model.Climb;
import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.repository.ClimbSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// Logs, lists and deletes climbing sessions. These are things I create and delete, so they are JPA entities.
// (The read-only climbing reports are in ClimbReportService and use plain SQL.)
@Service
public class ClimbSessionService {

    private final ClimbSessionRepository repository;

    public ClimbSessionService(ClimbSessionRepository repository) {
        this.repository = repository;
    }

    // One transaction: the session and all its climbs are saved together or not at all.
    // cascade = ALL on ClimbSession.climbs means save() on the session also inserts every climb.
    @Transactional
    public ClimbSession create(ClimbSessionRequest request) {
        ClimbSession session = new ClimbSession(request.sessionDate(), request.gym(), request.durationMinutes(),
                request.notes());
        for (ClimbRequest climbRequest : request.climbs()) {
            session.addClimb(new Climb(climbRequest.grade(), climbRequest.attempts(), climbRequest.sent()));
        }
        return repository.save(session);
    }

    // Newest first, both dates included. The climbs are loaded by the same query (see the repository).
    @Transactional(readOnly = true)
    public List<ClimbSession> findInRange(LocalDate from, LocalDate to) {
        return repository.findInRangeWithClimbs(from, to);
    }

    // true if the session existed and was deleted, false if there was no such id (the controller answers 404).
    // The delete query needs a transaction, hence @Transactional.
    @Transactional
    public boolean delete(Long id) {
        return repository.deleteSessionById(id) > 0;
    }
}
