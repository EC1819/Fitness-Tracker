package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.exception.ConflictException;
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
        JsonNode previousPlan = snapshot(existing);

        ProgramDay saved = applyPlan(existing, dayOfWeek, request);
        planChangeRepository.save(new PlanChange(saved, dayOfWeek, ChangeStatus.APPROVED, ProposedBy.ME,
                previousPlan, toJson(request), null, Instant.now()));

        return new SavedDay(saved, existing.isEmpty());
    }

    // Saves a proposal. The program itself is not touched.
    @Transactional
    public PlanChange propose(ProposalRequest request) {
        Optional<ProgramDay> current = programDayRepository.findByDayOfWeekWithExercises(request.dayOfWeek());

        return planChangeRepository.save(new PlanChange(current.orElse(null), request.dayOfWeek(),
                ChangeStatus.PROPOSED, request.proposedBy(), snapshot(current), toJson(request.plan()),
                request.reason(), null));
    }

    public List<PlanChange> getProposals(ChangeStatus status) {
        return planChangeRepository.findByStatusNewestFirst(status);
    }

    // Returns empty when there is no such proposal. Any exception rolls back everything done here.
    @Transactional
    public Optional<ProgramDay> approve(Long id) {
        Optional<PlanChange> found = planChangeRepository.findByIdWithDay(id);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        PlanChange proposal = found.get();
        requireStillProposed(proposal);

        int dayOfWeek = proposal.getDayOfWeek();
        Optional<ProgramDay> current = programDayRepository.findByDayOfWeekWithExercises(dayOfWeek);
        if (!matches(proposal.getPreviousPlan(), current)) {
            throw new ConflictException("The plan for this day changed after the proposal was made. "
                    + "Reject it and make a new proposal.");
        }

        // Mark the proposal first and send that update now. If another request is deciding the same
        // proposal, @Version stops this one here, before it touches the plan.
        proposal.approve(Instant.now());
        planChangeRepository.flush();

        ProgramDay day = applyPlan(current, dayOfWeek, toRequest(proposal.getNewPlan()));
        proposal.linkTo(day);
        return Optional.of(day);
    }

    @Transactional
    public Optional<PlanChange> reject(Long id) {
        Optional<PlanChange> found = planChangeRepository.findByIdWithDay(id);
        found.ifPresent(proposal -> {
            requireStillProposed(proposal);
            proposal.reject(Instant.now());
        });
        return found;
    }

    private void requireStillProposed(PlanChange proposal) {
        if (proposal.getStatus() != ChangeStatus.PROPOSED) {
            throw new ConflictException("This proposal was already " + proposal.getStatus().name().toLowerCase() + ".");
        }
    }

    // Is the day still what the proposal was based on? A null snapshot means the day did not exist.
    private boolean matches(JsonNode previousPlan, Optional<ProgramDay> current) {
        if (previousPlan == null || previousPlan.isNull()) {
            return current.isEmpty();
        }
        return current.isPresent() && toRequest(previousPlan).isSamePlanAs(ProgramDayRequest.from(current.get()));
    }

    // Writes the plan into the day, creating the day if needed. Used by PUT and by approve.
    // It records no history: each caller does that itself.
    private ProgramDay applyPlan(Optional<ProgramDay> existing, int dayOfWeek, ProgramDayRequest request) {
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
                        exercise.rirMin(), exercise.rirMax(), exercise.startWeightLbs(),
                        exercise.alternatives())));

        return programDayRepository.save(day);
    }

    private JsonNode snapshot(Optional<ProgramDay> day) {
        return day.map(existing -> toJson(ProgramDayRequest.from(existing))).orElse(null);
    }

    private JsonNode toJson(ProgramDayRequest plan) {
        return jsonMapper.valueToTree(plan);
    }

    private ProgramDayRequest toRequest(JsonNode plan) {
        return jsonMapper.treeToValue(plan, ProgramDayRequest.class);
    }
}
