package com.manny.fitness.repository;

import com.manny.fitness.model.ClimbSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface ClimbSessionRepository extends JpaRepository<ClimbSession, Long> {

    // The N+1 problem: climbs are LAZY, so a plain "select all sessions" runs 1 query for the sessions and then,
    // the moment the code touches session.getClimbs(), 1 more query PER session to load its climbs. 30 sessions
    // means 31 round trips to the database (1 + N). JOIN FETCH tells Hibernate to load the sessions and their
    // climbs together in ONE query, so the cost does not grow with the number of sessions.
    // LEFT (not inner) join so a session with no climbs is still returned, with an empty list.
    // sessionDate BETWEEN includes both ends. id DESC breaks ties between sessions on the same day (newest logged first).
    @Query("""
            SELECT DISTINCT s FROM ClimbSession s LEFT JOIN FETCH s.climbs
            WHERE s.sessionDate BETWEEN :from AND :to
            ORDER BY s.sessionDate DESC, s.id DESC
            """)
    List<ClimbSession> findInRangeWithClimbs(@Param("from") LocalDate from, @Param("to") LocalDate to);

    // A bulk delete: one DELETE statement, and Hibernate does NOT load the session or its climbs first.
    // The climbs are removed by the database itself (ON DELETE CASCADE on climbs.climb_session_id).
    // deleteById would load the session and, because of cascade = ALL, delete every climb row by row from Java.
    // The return value is the number of rows deleted: 1 if the session existed, 0 if not.
    @Modifying
    @Query("DELETE FROM ClimbSession s WHERE s.id = :id")
    int deleteSessionById(@Param("id") Long id);
}
