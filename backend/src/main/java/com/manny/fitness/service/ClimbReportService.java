package com.manny.fitness.service;

import com.manny.fitness.dto.ClimbProgressRow;
import com.manny.fitness.dto.PyramidRow;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

// The two read-only climbing reports, in plain SQL like WeeklySummaryService. They create and edit nothing and the
// result is not a table row, so there are no entities here. Neither query takes parameters: both cover all history.
@Service
public class ClimbReportService {

    // Query 3 of the design doc (the pyramid). WHERE sent = TRUE drops climbs that were only attempted.
    // CASE turns the number into a label: -1 is VB, everything else is 'V' + the number. Only grades with at least
    // one send appear. A grade with no sends has no row (it is not shown as 0).
    private static final String PYRAMID_SQL = """
            SELECT CASE
                       WHEN grade = -1 THEN 'VB'
                       ELSE 'V' || grade
                       END  AS climbing_grade,
                   COUNT(*) AS total_sends
            FROM climbs
            WHERE sent = TRUE
            GROUP BY grade
            ORDER BY grade
            """;

    // Query F (climbing progress). The CTE makes one row per session. LEFT JOIN keeps sessions with no climbs, and
    // MAX(...) FILTER (WHERE c.sent) is the hardest SENT grade (NULL if nothing was sent).
    // The outer MAX(...) OVER (ORDER BY session_date, id) is a running max: for each row, the highest hardest_send
    // from the first session up to and including this one. id is the final tie-breaker for two sessions on one day.
    private static final String PROGRESS_SQL = """
            WITH per_session AS (
                SELECT cs.id, cs.session_date, MAX(c.grade) FILTER (WHERE c.sent) AS hardest_send
                FROM climb_sessions cs
                LEFT JOIN climbs c ON c.climb_session_id = cs.id
                GROUP BY cs.id, cs.session_date
            )
            SELECT session_date, hardest_send,
                   MAX(hardest_send) OVER (ORDER BY session_date, id) AS best_so_far
            FROM per_session ORDER BY session_date, id
            """;

    private final JdbcClient jdbc;

    public ClimbReportService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<PyramidRow> pyramid() {
        return jdbc.sql(PYRAMID_SQL)
                .query((rs, rowNum) -> new PyramidRow(rs.getString("climbing_grade"), rs.getLong("total_sends")))
                .list();
    }

    // hardest_send and best_so_far can be NULL, so they are read as Integer objects (getInt would turn NULL into 0).
    @Transactional(readOnly = true)
    public List<ClimbProgressRow> progress() {
        return jdbc.sql(PROGRESS_SQL)
                .query((rs, rowNum) -> new ClimbProgressRow(
                        rs.getObject("session_date", LocalDate.class),
                        rs.getObject("hardest_send", Integer.class),
                        rs.getObject("best_so_far", Integer.class)))
                .list();
    }
}
