package com.manny.fitness.service;

import com.manny.fitness.dto.ClimbProgressRow;
import com.manny.fitness.dto.PyramidRow;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// Runs the pyramid (Query 3) and progress (Query F) SQL against a real PostgreSQL. Like WeeklySummaryServiceTest it
// builds its own schema and drops it afterwards. The service uses table names with no schema, so the connection's
// search_path is pointed at the test schema. Every test inserts its own rows with plain SQL.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + ClimbReportServiceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + ClimbReportServiceTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + ClimbReportServiceTest.SCHEMA
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ClimbReportServiceTest {

    static final String SCHEMA = "climb_report_test";

    private static final LocalDate D1 = LocalDate.of(2001, 3, 1);
    private static final LocalDate D2 = LocalDate.of(2001, 3, 2);
    private static final LocalDate D3 = LocalDate.of(2001, 3, 3);
    private static final LocalDate D4 = LocalDate.of(2001, 3, 4);

    @Autowired
    private ClimbReportService service;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + t("climb_sessions") + " CASCADE");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    // ---------- pyramid ----------

    @Test
    void anEmptyDatabaseGivesAnEmptyPyramid() {
        assertEquals(List.of(), service.pyramid());
    }

    @Test
    void thePyramidCountsSendsPerGradeAcrossSessions() {
        long first = session(D1);
        climb(first, 2, 1, true);
        climb(first, 2, 3, true);
        climb(first, 3, 1, true);
        long second = session(D2);
        climb(second, 2, 1, true);
        climb(second, 3, 2, true);

        assertEquals(List.of(new PyramidRow("V2", 3), new PyramidRow("V3", 2)), service.pyramid());
    }

    @Test
    void climbsThatWereNotSentAreNotCounted() {
        long session = session(D1);
        climb(session, 4, 1, true);
        climb(session, 4, 6, false);  // attempted, not sent: same grade, not counted
        climb(session, 7, 9, false);  // a grade with no sends at all does not appear

        assertEquals(List.of(new PyramidRow("V4", 1)), service.pyramid());
    }

    @Test
    void gradeMinusOneIsLabelledVbAndV0IsV0() {
        long session = session(D1);
        climb(session, -1, 1, true);
        climb(session, 0, 1, true);

        assertEquals(List.of(new PyramidRow("VB", 1), new PyramidRow("V0", 1)), service.pyramid());
    }

    @Test
    void thePyramidIsOrderedByGradeNumberNotByLabelText() {
        // As text "V10" sorts before "V2". The query orders by the number, so V10 must come last.
        long session = session(D1);
        climb(session, 10, 1, true);
        climb(session, 2, 1, true);
        climb(session, -1, 1, true);
        climb(session, 17, 1, true);

        assertEquals(List.of(new PyramidRow("VB", 1), new PyramidRow("V2", 1), new PyramidRow("V10", 1),
                new PyramidRow("V17", 1)), service.pyramid());
    }

    @Test
    void aSessionWithNoClimbsAddsNothingToThePyramid() {
        session(D1);

        assertEquals(List.of(), service.pyramid());
    }

    // ---------- progress ----------

    @Test
    void anEmptyDatabaseGivesNoProgressRows() {
        assertEquals(List.of(), service.progress());
    }

    @Test
    void bestSoFarIsARunningMaxThatNeverGoesDown() {
        climb(session(D1), 3, 1, true);
        climb(session(D2), 5, 2, true);
        climb(session(D3), 2, 1, true);   // an easier day: the best so far stays 5
        climb(session(D4), 6, 4, true);

        assertEquals(List.of(
                new ClimbProgressRow(D1, 3, 3),
                new ClimbProgressRow(D2, 5, 5),
                new ClimbProgressRow(D3, 2, 5),
                new ClimbProgressRow(D4, 6, 6)), service.progress());
    }

    @Test
    void hardestSendIgnoresClimbsThatWereNotSent() {
        long session = session(D1);
        climb(session, 3, 1, true);
        climb(session, 8, 7, false); // harder but not sent: must not count

        assertEquals(List.of(new ClimbProgressRow(D1, 3, 3)), service.progress());
    }

    @Test
    void aSessionWithNoSendsHasNullHardestSendAndKeepsTheEarlierBest() {
        climb(session(D1), 4, 1, true);
        session(D2);                              // no climbs at all
        climb(session(D3), 9, 5, false);          // climbs, but none sent

        assertEquals(List.of(
                new ClimbProgressRow(D1, 4, 4),
                new ClimbProgressRow(D2, null, 4),
                new ClimbProgressRow(D3, null, 4)), service.progress());
    }

    @Test
    void bestSoFarIsNullUntilTheFirstSendAndAVbSendIsMinusOneNotNull() {
        session(D1);                              // nothing yet
        climb(session(D2), 3, 8, false);          // still nothing sent
        climb(session(D3), -1, 2, true);          // the first send ever is a VB
        climb(session(D4), 1, 1, true);

        assertEquals(List.of(
                new ClimbProgressRow(D1, null, null),
                new ClimbProgressRow(D2, null, null),
                new ClimbProgressRow(D3, -1, -1),
                new ClimbProgressRow(D4, 1, 1)), service.progress());
    }

    @Test
    void rowsAreOrderedByDateNoMatterWhenTheyWereLogged() {
        climb(session(D3), 5, 1, true);   // logged first, but happened last
        climb(session(D1), 2, 1, true);
        climb(session(D2), 4, 1, true);

        assertEquals(List.of(
                new ClimbProgressRow(D1, 2, 2),
                new ClimbProgressRow(D2, 4, 4),
                new ClimbProgressRow(D3, 5, 5)), service.progress());
    }

    @Test
    void twoSessionsOnTheSameDayAreOrderedByIdAndEachSeesOnlyTheEarlierOne() {
        // Without the id tie-breaker both rows would be "peers" and would both show 4 as the best so far.
        climb(session(D1), 2, 1, true);   // lower id
        climb(session(D1), 4, 1, true);   // higher id, same date

        assertEquals(List.of(
                new ClimbProgressRow(D1, 2, 2),
                new ClimbProgressRow(D1, 4, 4)), service.progress());
    }

    @Test
    void sameDaySessionsInTheOtherOrderGiveTheOtherRunningMax() {
        climb(session(D1), 4, 1, true);   // lower id
        climb(session(D1), 2, 1, true);   // higher id: the best so far is already 4

        assertEquals(List.of(
                new ClimbProgressRow(D1, 4, 4),
                new ClimbProgressRow(D1, 2, 4)), service.progress());
    }

    @Test
    void theCteIsOnlyForReadabilityTheSameRowsComeFromOneGroupedQuery() {
        // design-v2.md section 5.2 says query F does not need its CTE: PostgreSQL allows a window function around
        // an aggregate in a grouped query. This runs that one-query form on messy data and compares the rows.
        session(D1);                                   // no climbs
        climb(session(D2), 3, 1, true);
        climb(session(D2), 7, 2, false);               // same day, nothing sent
        long busy = session(D2);
        climb(busy, 5, 1, true);
        climb(busy, 1, 1, true);
        climb(session(D4), 4, 3, true);                // an easier day after a harder one
        climb(session(D3), -1, 1, true);

        List<ClimbProgressRow> withoutCte = jdbc.query("""
                SELECT cs.session_date,
                       MAX(c.grade) FILTER (WHERE c.sent) AS hardest_send,
                       MAX(MAX(c.grade) FILTER (WHERE c.sent)) OVER (ORDER BY cs.session_date, cs.id) AS best_so_far
                FROM %s cs
                LEFT JOIN %s c ON c.climb_session_id = cs.id
                GROUP BY cs.id, cs.session_date
                ORDER BY cs.session_date, cs.id
                """.formatted(t("climb_sessions"), t("climbs")),
                (rs, rowNum) -> new ClimbProgressRow(
                        rs.getObject("session_date", LocalDate.class),
                        rs.getObject("hardest_send", Integer.class),
                        rs.getObject("best_so_far", Integer.class)));

        assertEquals(6, withoutCte.size());
        assertEquals(withoutCte, service.progress());
    }

    // ---------- helpers: plain inserts so each test shows exactly the data it uses ----------

    private static String t(String table) {
        return SCHEMA + "." + table;
    }

    private long session(LocalDate date) {
        return jdbc.queryForObject("INSERT INTO " + t("climb_sessions") + " (session_date, gym) "
                + "VALUES (?, 'BROOKLINE') RETURNING id", Long.class, date);
    }

    // Adds a climb to a session and returns the session id, so a test can write climb(session(D1), 3, 1, true).
    private long climb(long sessionId, int grade, int attempts, boolean sent) {
        jdbc.update("INSERT INTO " + t("climbs") + " (climb_session_id, grade, attempts, sent) VALUES (?, ?, ?, ?)",
                sessionId, grade, attempts, sent);
        return sessionId;
    }
}
