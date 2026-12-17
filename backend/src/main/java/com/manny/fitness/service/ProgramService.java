package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.repository.PlanChangeRepository;
import com.manny.fitness.repository.ProgramDayRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
public class ProgramService {

    private final ProgramDayRepository programDayRepository;
    private final PlanChangeRepository planChangeRepository;
    private final JsonMapper jsonMapper;

    public ProgramService(ProgramDayRepository programDayRepository, PlanChangeRepository planChangeRepository,
                          JsonMapper jsonMapper) {
        this.programDayRepository = programDayRepository;
        this.planChangeRepository = planChangeRepository;
        this.jsonMapper = jsonMapper;
    }

    // created is true when the weekday had no plan before, so the controller can answer 201.
    public record SavedDay(ProgramDay day, boolean created) {
    }

    public List<ProgramDay> getProgram() {
        return programDayRepository.findAllWithExercises();
    }

    // The weekday comes from the date the client sends, never from the server's clock.
    public Optional<ProgramDay> getDayFor(LocalDate date) {
        return programDayRepository.findByDayOfWeekWithExercises(date.getDayOfWeek().getValue());
    }

    public List<PlanChange> getChanges() {
        return planChangeRepository.findAllNewestFirst();
    }

    // One transaction: the new plan and its history row are both saved, or neither is.
    @Transactional
    public SavedDay replaceDay(int dayOfWeek, ProgramDayRequest request) {
        Optional<ProgramDay> existing = programDayRepository.findByDayOfWeekWithExercises(dayOfWeek);

        // Take the "before" snapshot first, while the day still holds its old values.
        JsonNode previousPlan = existing.map(day -> toJson(ProgramDayRequest.from(day))).orElse(null);

        ProgramDay day;
        if (existing.isPresent()) {
            day = existing.get();
            day.update(request.sessionType(), request.name(), request.location(), request.startTime());
            day.clearExercises();
            // Send the deletes to the database now. Otherwise Hibernate inserts the new exercises first
            // and they collide with the old ones on the unique (program_day_id, position) constraint.
            programDayRepository.flush();
        } else {
            day = new ProgramDay(dayOfWeek, request.sessionType(), request.name(), request.location(),
                    request.startTime());
        }

        // Added in position order so the response matches what a later GET returns.
        request.exercises().stream()
                .sorted(Comparator.comparing(PlannedExerciseRequest::position))
                .forEach(exercise -> day.addExercise(new PlannedExercise(exercise.position(),
                        exercise.exerciseName(), exercise.sets(), exercise.repMin(), exercise.repMax(),
                        exercise.rirMin(), exercise.rirMax(), exercise.startWeightLbs())));

        ProgramDay saved = programDayRepository.save(day);
        planChangeRepository.save(new PlanChange(saved, ChangeStatus.APPROVED, ProposedBy.ME, previousPlan,
                toJson(request), null, Instant.now()));

        return new SavedDay(saved, existing.isEmpty());
    }

    private JsonNode toJson(ProgramDayRequest plan) {
        return jsonMapper.valueToTree(plan);
    }
}
