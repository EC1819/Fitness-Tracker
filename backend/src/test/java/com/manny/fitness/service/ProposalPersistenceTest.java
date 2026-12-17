package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.repository.PlanChangeRepository;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

// The parts mocks cannot prove: weights that really went through JSONB, and the @Version check.
// Like ProgramServiceRollbackTest, it uses its own schema and drops it afterwards.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ProposalPersistenceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ProposalPersistenceTest.SCHEMA
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ProposalPersistenceTest {

    static final String SCHEMA = "proposal_persistence_test";

    @Autowired
    private ProgramService service;

    @Autowired
    private PlanChangeRepository planChangeRepository;

    @Autowired
    private JdbcTemplate jdbc;

    // Every test starts with an empty plan and no forced failure.
    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("DROP TRIGGER IF EXISTS force_failure ON " + SCHEMA + ".plan_changes");
        jdbc.execute("DROP TRIGGER IF EXISTS force_failure ON " + SCHEMA + ".planned_exercises");
        jdbc.execute("TRUNCATE " + SCHEMA + ".program_days, " + SCHEMA + ".plan_changes CASCADE");
        jdbc.execute("CREATE OR REPLACE FUNCTION " + SCHEMA + ".force_failure() RETURNS trigger "
                + "AS $$ BEGIN RAISE EXCEPTION 'forced failure'; END $$ LANGUAGE plpgsql");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void weightsReadBackFromJsonbAreNotStale() {
        service.replaceDay(1, plan("70", "62.5"));
        PlanChange proposal = propose(plan("75", "67.5"));

        service.approve(proposal.getId()).orElseThrow();

        assertEquals(List.of(new BigDecimal("75.00"), new BigDecimal("67.50")), savedWeights());
        assertEquals("APPROVED", jdbc.queryForObject(
                "SELECT status FROM " + SCHEMA + ".plan_changes WHERE id = ?", String.class, proposal.getId()));
        // One row from the PUT and one for the proposal. Approving added none.
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + ".plan_changes", Integer.class));
    }

    @Test
    void anOutOfDateCopyOfAProposalCannotBeSaved() {
        service.replaceDay(1, plan("70"));
        Long id = propose(plan("75")).getId();
        // What a second request would be holding: the proposal as it was before the first one decided it.
        PlanChange outOfDate = planChangeRepository.findByIdWithDay(id).orElseThrow();

        service.approve(id);
        outOfDate.reject(Instant.now());

        assertThrows(OptimisticLockingFailureException.class, () -> planChangeRepository.save(outOfDate));
        assertEquals(ChangeStatus.APPROVED, planChangeRepository.findByIdWithDay(id).orElseThrow().getStatus());
    }

    // Saving a plan row used to be followed by a useless UPDATE, because Hibernate saw numbers in the JSON
    // snapshots as "changed". That raised the version at once. Every new row must start at version 0.
    @Test
    void newPlanRowsAreNotUpdatedRightAfterTheInsert() {
        service.replaceDay(1, plan("70", "62.5"));
        propose(plan("75", "67.5"));

        assertEquals(List.of(0L, 0L), jdbc.queryForList(
                "SELECT version FROM " + SCHEMA + ".plan_changes ORDER BY id", Long.class));
    }

    // The three failures below are forced by database triggers. In each one the approval is part-way through
    // (the proposal is marked, the old exercises are deleted) when it fails, so a leftover would show.
    @Test
    void failureWhileInsertingTheNewExercisesLeavesTheDayAndProposalUntouched() {
        service.replaceDay(1, plan("70", "62.5"));
        Long id = propose(plan("75", "67.5", "80")).getId();
        failWhenExercisesAreInserted();

        assertFailsWith("forced failure", () -> service.approve(id));

        assertStillOriginalAndProposed(id);
    }

    @Test
    void failureAtCommitLeavesTheDayAndProposalUntouched() {
        service.replaceDay(1, plan("70", "62.5"));
        Long id = propose(plan("75", "67.5", "80")).getId();
        jdbc.execute("CREATE CONSTRAINT TRIGGER force_failure AFTER UPDATE ON " + SCHEMA + ".plan_changes "
                + "DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION " + SCHEMA + ".force_failure()");

        assertFailsWith("forced failure", () -> service.approve(id));

        assertStillOriginalAndProposed(id);
    }

    @Test
    void failureWhileCreatingANewDayLeavesNoDayBehind() {
        Long id = service.propose(new ProposalRequest(3, plan("70"), null, ProposedBy.CLAUDE)).getId();
        failWhenExercisesAreInserted();

        assertFailsWith("forced failure", () -> service.approve(id));

        assertEquals(0, count("program_days"));
        assertEquals(0, count("planned_exercises"));
        assertEquals("PROPOSED", jdbc.queryForObject(
                "SELECT status FROM " + SCHEMA + ".plan_changes WHERE id = ?", String.class, id));
        assertEquals(1, count("plan_changes"));
    }

    // The proposed plan never reached the day: name, exercises and weights are the saved ones, the proposal
    // is still PROPOSED with no decision date, nothing was linked or counted, and no history row was added.
    private void assertStillOriginalAndProposed(Long id) {
        assertEquals("Push", jdbc.queryForObject("SELECT name FROM " + SCHEMA + ".program_days", String.class));
        assertEquals(1, count("program_days"));
        assertEquals(List.of("Lift 1", "Lift 2"),
                jdbc.queryForList("SELECT exercise_name FROM " + SCHEMA + ".planned_exercises ORDER BY position",
                        String.class));
        assertEquals(List.of(new BigDecimal("70.00"), new BigDecimal("62.50")), savedWeights());

        var proposal = jdbc.queryForMap("SELECT status, decided_at, version FROM " + SCHEMA
                + ".plan_changes WHERE id = ?", id);
        assertEquals("PROPOSED", proposal.get("status"));
        assertNull(proposal.get("decided_at"));
        assertEquals(0L, proposal.get("version"));
        // The row from the PUT, plus the proposal. Approving must not add a third.
        assertEquals(2, count("plan_changes"));
    }

    private void failWhenExercisesAreInserted() {
        jdbc.execute("CREATE TRIGGER force_failure BEFORE INSERT ON " + SCHEMA + ".planned_exercises "
                + "FOR EACH ROW EXECUTE FUNCTION " + SCHEMA + ".force_failure()");
    }

    private void assertFailsWith(String reason, Runnable action) {
        RuntimeException failure = assertThrows(RuntimeException.class, action::run);
        String cause = NestedExceptionUtils.getMostSpecificCause(failure).getMessage();
        assertTrue(cause.contains(reason), cause);
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + SCHEMA + "." + table, Integer.class);
    }

    private PlanChange propose(ProgramDayRequest plan) {
        return service.propose(new ProposalRequest(1, plan, null, ProposedBy.CLAUDE));
    }

    private List<BigDecimal> savedWeights() {
        return jdbc.queryForList("SELECT start_weight_lbs FROM " + SCHEMA + ".planned_exercises ORDER BY position",
                BigDecimal.class);
    }

    private ProgramDayRequest plan(String... weights) {
        List<PlannedExerciseRequest> exercises = IntStream.range(0, weights.length)
                .mapToObj(i -> new PlannedExerciseRequest(i + 1, "Lift " + (i + 1), 3, 5, 8, 1, 2,
                        new BigDecimal(weights[i])))
                .toList();
        return new ProgramDayRequest(SessionType.LIFT, "Push", null, null, exercises);
    }
}
