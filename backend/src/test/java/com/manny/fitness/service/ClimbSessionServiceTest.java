package com.manny.fitness.service;

import com.manny.fitness.dto.ClimbRequest;
import com.manny.fitness.dto.ClimbSessionRequest;
import com.manny.fitness.model.Climb;
import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.model.Gym;
import com.manny.fitness.repository.ClimbSessionRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Saves, lists and deletes climbing sessions in a real PostgreSQL. Like PlanPersistenceTest it builds its own schema
// and drops it afterwards, so your real sessions are never read or changed. Reads happen outside any transaction of
// the test, which is how the controller reads (open-in-view is off), so a lazy-loading mistake would show up here.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ClimbSessionServiceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ClimbSessionServiceTest.SCHEMA,
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClimbSessionServiceTest {

    static final String SCHEMA = "climb_session_service_test";

    private static final LocalDate MARCH_1 = LocalDate.of(2001, 3, 1);
    private static final LocalDate MARCH_2 = LocalDate.of(2001, 3, 2);
    private static final LocalDate MARCH_3 = LocalDate.of(2001, 3, 3);
    private static final LocalDate MARCH_4 = LocalDate.of(2001, 3, 4);

    @Autowired
    private ClimbSessionService service;

    @Autowired
    private ClimbSessionRepository repository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + t("climb_sessions") + " CASCADE"); // CASCADE also empties climbs
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- create ----------

    @Test
    void aSessionIsSavedTogetherWithAllItsClimbs() {
        ClimbSessionRequest request = new ClimbSessionRequest(MARCH_4, Gym.SOUTH_BOSTON, 90, "Felt good", List.of(
                new ClimbRequest(2, 1, true), new ClimbRequest(-1, 3, false), new ClimbRequest(5, 4, true)));

        ClimbSession saved = service.create(request);

        assertNotNull(saved.getId());
        assertEquals(3, saved.getClimbs().size());
        saved.getClimbs().forEach(climb -> assertNotNull(climb.getId()));

        assertEquals(1, count("climb_sessions"));
        assertEquals(3, count("climbs"));
        assertEquals("SOUTH_BOSTON", jdbc.queryForObject(
                "SELECT gym FROM " + t("climb_sessions") + " WHERE id = ?", String.class, saved.getId()));
        assertEquals(90, jdbc.queryForObject(
                "SELECT duration_minutes FROM " + t("climb_sessions") + " WHERE id = ?", Integer.class, saved.getId()));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM " + t("climbs")
                + " WHERE climb_session_id = ? AND grade = -1 AND attempts = 3 AND sent = FALSE",
                Integer.class, saved.getId()));
    }

    @Test
    void aSessionWithNoClimbsIsSaved() {
        ClimbSession saved = service.create(new ClimbSessionRequest(MARCH_4, Gym.BROOKLINE, null, null, List.of()));

        assertNotNull(saved.getId());
        assertEquals(1, count("climb_sessions"));
        assertEquals(0, count("climbs"));
        assertNull(saved.getDurationMinutes());
        assertNull(saved.getNotes());
    }

    @Test
    void ifOneClimbCannotBeSavedNothingIsSaved() {
        // The controller would reject grade 99 with a 400. Called directly, the database CHECK rejects it instead,
        // and the session that was already inserted must be rolled back with it (one transaction).
        ClimbSessionRequest request = new ClimbSessionRequest(MARCH_4, Gym.BROOKLINE, null, null, List.of(
                new ClimbRequest(2, 1, true), new ClimbRequest(99, 1, true)));

        assertThrows(DataIntegrityViolationException.class, () -> service.create(request));

        assertEquals(0, count("climb_sessions"));
        assertEquals(0, count("climbs"));
    }

    // ---------- list ----------

    @Test
    void listingIsNewestFirstAndIncludesBothEndsOfTheRange() {
        service.create(session(MARCH_1, 1));
        ClimbSession second = service.create(session(MARCH_2, 1));
        ClimbSession thirdA = service.create(session(MARCH_3, 1));
        ClimbSession thirdB = service.create(session(MARCH_3, 2)); // same day, logged later
        service.create(session(MARCH_4, 1));

        List<ClimbSession> found = service.findInRange(MARCH_2, MARCH_3);

        // The two ends (March 2 and March 3) are included, March 1 and March 4 are not.
        // On March 3 the session logged last (higher id) comes first.
        assertEquals(List.of(thirdB.getId(), thirdA.getId(), second.getId()),
                found.stream().map(ClimbSession::getId).toList());
    }

    @Test
    void aSingleDayRangeReturnsThatDay() {
        service.create(session(MARCH_1, 1));
        ClimbSession onTheDay = service.create(session(MARCH_2, 1));
        service.create(session(MARCH_3, 1));

        List<ClimbSession> found = service.findInRange(MARCH_2, MARCH_2);

        assertEquals(1, found.size());
        assertEquals(onTheDay.getId(), found.get(0).getId());
    }

    @Test
    void anEmptyRangeGivesAnEmptyList() {
        service.create(session(MARCH_1, 1));

        assertEquals(List.of(), service.findInRange(MARCH_3, MARCH_4));
    }

    @Test
    void aSessionWithNoClimbsIsStillListedWithAnEmptyClimbList() {
        // This is why the query uses LEFT JOIN FETCH. An inner join would drop this session.
        service.create(new ClimbSessionRequest(MARCH_2, Gym.BROOKLINE, null, null, List.of()));
        service.create(session(MARCH_3, 2));

        List<ClimbSession> found = service.findInRange(MARCH_1, MARCH_4);

        assertEquals(2, found.size());
        assertEquals(2, found.get(0).getClimbs().size());
        assertEquals(0, found.get(1).getClimbs().size());
    }

    @Test
    void climbsComeBackInTheOrderTheyWereLogged() {
        service.create(new ClimbSessionRequest(MARCH_2, Gym.BROOKLINE, null, null, List.of(
                new ClimbRequest(5, 1, true), new ClimbRequest(1, 1, true), new ClimbRequest(9, 1, false))));

        List<Integer> grades = service.findInRange(MARCH_1, MARCH_4).get(0).getClimbs().stream()
                .map(Climb::getGrade).toList();

        assertEquals(List.of(5, 1, 9), grades);
    }

    @Test
    void listingUsesOneStatementHoweverManySessionsThereAre() {
        // The N+1 check. Five sessions with three climbs each. With one query per session this would be 6 statements.
        for (int day = 1; day <= 5; day++) {
            service.create(session(LocalDate.of(2001, 3, day), 3));
        }
        Statistics statistics = freshStatistics();

        List<ClimbSession> found = service.findInRange(MARCH_1, LocalDate.of(2001, 3, 5));

        // Reading getClimbs() here is outside any transaction: it would throw LazyInitializationException
        // if the climbs had not been loaded by the same query.
        assertEquals(5, found.size());
        found.forEach(session -> assertEquals(3, session.getClimbs().size()));
        assertEquals(1, statistics.getPrepareStatementCount());
    }

    // ---------- delete ----------

    @Test
    void deletingASessionRemovesItsClimbsAndLeavesTheOthersAlone() {
        ClimbSession doomed = service.create(session(MARCH_2, 3));
        ClimbSession kept = service.create(session(MARCH_3, 2));

        assertTrue(service.delete(doomed.getId()));

        assertEquals(1, count("climb_sessions"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + t("climbs") + " WHERE climb_session_id = ?",
                Integer.class, doomed.getId()));
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM " + t("climbs") + " WHERE climb_session_id = ?",
                Integer.class, kept.getId()));
    }

    @Test
    void deletingASessionIsOneStatementSoTheDatabaseDoesTheCascade() {
        // If Hibernate deleted the climbs itself (as deleteById would, because of cascade = ALL) there would be one
        // DELETE per climb plus one for the session. One statement means ON DELETE CASCADE removed the climbs.
        ClimbSession doomed = service.create(session(MARCH_2, 4));
        Statistics statistics = freshStatistics();

        assertTrue(service.delete(doomed.getId()));

        assertEquals(1, statistics.getPrepareStatementCount());
        assertEquals(0, count("climbs"));
    }

    @Test
    void deletingAnIdThatDoesNotExistReturnsFalseAndChangesNothing() {
        ClimbSession existing = service.create(session(MARCH_2, 2));

        assertFalse(service.delete(existing.getId() + 1000));

        assertEquals(1, count("climb_sessions"));
        assertEquals(2, count("climbs"));
    }

    @Test
    void deletingTheSameSessionTwiceIsTrueThenFalse() {
        ClimbSession session = service.create(session(MARCH_2, 1));

        assertTrue(service.delete(session.getId()));
        assertFalse(service.delete(session.getId()));
    }

    // ---------- orphanRemoval ----------

    @Test
    void aClimbRemovedFromTheListIsDeletedFromTheDatabase() {
        Long id = service.create(session(MARCH_2, 3)).getId();

        // Needs one open transaction: the lazy list is loaded, one climb is removed, and the commit flushes the change.
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            ClimbSession loaded = repository.findById(id).orElseThrow();
            loaded.getClimbs().remove(0);
        });

        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM " + t("climbs") + " WHERE climb_session_id = ?",
                Integer.class, id));
        assertEquals(1, count("climb_sessions"));
    }

    // ---------- helpers ----------

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + t(table), Integer.class);
    }

    // A session on that date with the given number of climbs (V2, sent on the first try).
    private static ClimbSessionRequest session(LocalDate date, int climbs) {
        List<ClimbRequest> climbRequests = new java.util.ArrayList<>();
        for (int i = 0; i < climbs; i++) {
            climbRequests.add(new ClimbRequest(2, 1, true));
        }
        return new ClimbSessionRequest(date, Gym.BROOKLINE, 60, null, climbRequests);
    }

    private Statistics freshStatistics() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        return statistics;
    }
}
