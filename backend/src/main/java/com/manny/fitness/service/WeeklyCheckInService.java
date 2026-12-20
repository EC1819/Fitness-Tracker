package com.manny.fitness.service;

import com.manny.fitness.dto.WeeklyCheckInRequest;
import com.manny.fitness.model.WeeklyCheckIn;
import com.manny.fitness.repository.WeeklyCheckInRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

@Service
public class WeeklyCheckInService {

    // created tells the controller whether to answer 201 (new row) or 200 (existing row updated).
    public record SavedCheckIn(WeeklyCheckIn checkIn, boolean created) {
    }

    private final WeeklyCheckInRepository repository;

    public WeeklyCheckInService(WeeklyCheckInRepository repository) {
        this.repository = repository;
    }

    // Upsert = update if it exists, insert if it does not. weekStart must already be a Monday; the controller checks.
    @Transactional
    public SavedCheckIn save(LocalDate weekStart, WeeklyCheckInRequest request) {
        Optional<WeeklyCheckIn> existing = repository.findByWeekStart(weekStart);

        if (existing.isPresent()) {
            // The entity is "managed" inside this transaction, so Hibernate writes the changes when it commits.
            // saveAndFlush sends the UPDATE now, so a database error shows up here and not later.
            WeeklyCheckIn checkIn = existing.get();
            checkIn.update(request.averageWeightLbs(), request.waistInches(), request.notes());
            return new SavedCheckIn(repository.saveAndFlush(checkIn), false);
        }

        WeeklyCheckIn created = new WeeklyCheckIn(weekStart, request.averageWeightLbs(), request.waistInches(),
                request.notes());
        return new SavedCheckIn(repository.saveAndFlush(created), true);
    }

    // Like save, but a null field keeps its saved value instead of erasing it. Used by Claude's check-in tool.
    // Loading and saving share one transaction, because save joins the one this method started.
    @Transactional
    public SavedCheckIn merge(LocalDate weekStart, WeeklyCheckInRequest changes) {
        WeeklyCheckInRequest merged = repository.findByWeekStart(weekStart)
                .map(saved -> new WeeklyCheckInRequest(
                        changes.averageWeightLbs() == null ? saved.getAverageWeightLbs() : changes.averageWeightLbs(),
                        changes.waistInches() == null ? saved.getWaistInches() : changes.waistInches(),
                        changes.notes() == null ? saved.getNotes() : changes.notes()))
                .orElse(changes);
        return save(weekStart, merged);
    }
}
