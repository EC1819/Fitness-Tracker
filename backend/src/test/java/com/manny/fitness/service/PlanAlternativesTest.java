package com.manny.fitness.service;

import com.manny.fitness.dto.PlannedExerciseRequest;
import com.manny.fitness.dto.ProgramDayRequest;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.exception.ConflictException;
import com.manny.fitness.model.ProposedBy;
import com.manny.fitness.model.SessionType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// Alternatives saved to and read from a real PostgreSQL, and what they mean for proposals made before V4.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + PlanAlternativesTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + PlanAlternativesTest.SCHEMA,
        "spring.datasource.hikari.maximum-pool-size=4"
})
@DirtiesContext
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PlanAlternativesTest {

    static final String SCHEMA = "plan_alternatives_test";

    @Autowired
    private ProgramService service;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".program_days, " + SCHEMA + ".plan_changes CASCADE");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    private static PlannedExerciseRequest row(List<String> alternatives) {
        return new PlannedExerciseRequest(1, "Row", 3, 8, 12, 1, 2, BigDecimal.valueOf(120), alternatives);
    }

    private static ProgramDayRequest plan(List<String> alternatives) {
        return new ProgramDayRequest(SessionType.LIFT, "Pull", null, null, List.of(row(alternatives)));
    }

    private List<String> savedAlternatives() {
        return service.getProgram().get(0).getExercises().get(0).getAlternatives();
    }

    @Test
    void alternativesAreSavedInOrderAndReplaced() {
        service.replaceDay(1, plan(List.of("Cable row", "T-bar row")));
        assertEquals(List.of("Cable row", "T-bar row"), savedAlternatives());

        service.replaceDay(1, plan(null));
        assertEquals(List.of(), savedAlternatives());
    }

    // Snapshots from before V4 have no "alternatives" at all. The UPDATE makes this proposal look like one of those.
    @Test
    void aProposalFromBeforeV4CanStillBeApproved() {
        service.replaceDay(1, plan(null));
        Long id = service.propose(new ProposalRequest(1, plan(null), "Older than V4", ProposedBy.CLAUDE)).getId();
        for (String column : List.of("previous_plan", "new_plan")) {
            jdbc.update("UPDATE " + SCHEMA + ".plan_changes SET " + column + " = " + column
                    + " #- '{exercises,0,alternatives}' WHERE id = ?", id);
        }
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + SCHEMA + ".plan_changes WHERE id = ? "
                + "AND (previous_plan::text LIKE '%alternatives%' OR new_plan::text LIKE '%alternatives%')", Integer.class, id));

        assertTrue(service.approve(id).isPresent());
    }

    @Test
    void changingOnlyTheAlternativesMakesAWaitingProposalStale() {
        service.replaceDay(1, plan(null));
        Long id = service.propose(new ProposalRequest(1, plan(null), null, ProposedBy.CLAUDE)).getId();

        service.replaceDay(1, plan(List.of("Cable row")));

        assertThrows(ConflictException.class, () -> service.approve(id));
    }

    @Test
    void theRulesForAlternatives() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();

            assertTrue(validator.validate(row(List.of("a", "b", "c", "d", "e"))).isEmpty());
            for (List<String> wrong : List.of(Collections.nCopies(6, "Cable row"), List.of(" "),
                    List.of("x".repeat(101)), List.of("  ROW "))) {
                Set<ConstraintViolation<PlannedExerciseRequest>> violations = validator.validate(row(wrong));
                assertEquals(1, violations.size(), wrong + " -> " + violations);
            }
        }
    }
}
