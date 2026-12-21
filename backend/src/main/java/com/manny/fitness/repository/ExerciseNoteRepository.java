package com.manny.fitness.repository;

import com.manny.fitness.dto.LastNoteRow;
import com.manny.fitness.dto.PinnedNoteResponse;
import com.manny.fitness.service.CurrentTraining;
import com.manny.fitness.service.HistoryScope;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

// Plain SQL instead of an entity, because both features need something only PostgreSQL has: DISTINCT ON and ON CONFLICT.
@Repository
public class ExerciseNoteRepository {

    // DISTINCT ON keeps the first row for each name key, and ORDER BY decides which row is first: the newest date,
    // then the workout saved last, then the last position in it. The key ignores case and extra spaces.
    // WHERE drops rows with nothing to show before that choice, so a newer empty row can't hide an older note.
    // '\S' is any character that isn't a space (the backslash is doubled because this is a Java string).
    // The scope is in the WHERE too: with CURRENT, a note from an imported or pre-start workout is never the last one.
    private static final String LAST_NOTES_SQL = """
            SELECT DISTINCT ON (lower(btrim(regexp_replace(we.exercise_name, '\\s+', ' ', 'g'))))
                   we.exercise_name, w.workout_date, we.note, we.tags
            FROM workout_exercises we
            JOIN workouts w ON w.id = we.workout_id
            WHERE (we.note ~ '\\S' OR we.tags <> '{}')
              AND %s
            ORDER BY lower(btrim(regexp_replace(we.exercise_name, '\\s+', ' ', 'g'))),
                     w.workout_date DESC, w.id DESC, we.position DESC
            """.formatted(CurrentTraining.SQL_IN_SCOPE);

    // ON CONFLICT: if the key is already there, update that row instead of inserting. EXCLUDED is the row that could
    // not be inserted. It's one statement, so two requests at once can't both insert.
    private static final String PIN_SQL = """
            INSERT INTO exercise_pinned_notes (exercise_key, exercise_name, note)
            VALUES (:key, :exerciseName, :note)
            ON CONFLICT (exercise_key) DO UPDATE
                SET exercise_name = EXCLUDED.exercise_name, note = EXCLUDED.note, updated_at = now()
            RETURNING exercise_name, note, updated_at
            """;

    private final JdbcClient jdbc;
    private final CurrentTraining currentTraining;

    public ExerciseNoteRepository(JdbcClient jdbc, CurrentTraining currentTraining) {
        this.jdbc = jdbc;
        this.currentTraining = currentTraining;
    }

    public List<LastNoteRow> findLastNotes(HistoryScope scope) {
        return currentTraining.bind(jdbc.sql(LAST_NOTES_SQL), scope)
                .query((rs, rowNum) -> new LastNoteRow(
                        rs.getString("exercise_name"),
                        rs.getObject("workout_date", LocalDate.class),
                        rs.getString("note"),
                        List.of((String[]) rs.getArray("tags").getArray())))
                .list();
    }

    public List<PinnedNoteResponse> findPinnedNotes() {
        return jdbc.sql("SELECT exercise_name, note, updated_at FROM exercise_pinned_notes ORDER BY exercise_key")
                .query(ExerciseNoteRepository::toPinnedNote)
                .list();
    }

    public PinnedNoteResponse savePinnedNote(String key, String exerciseName, String note) {
        return jdbc.sql(PIN_SQL)
                .param("key", key)
                .param("exerciseName", exerciseName)
                .param("note", note)
                .query(ExerciseNoteRepository::toPinnedNote)
                .single();
    }

    // true if there was a note to delete.
    public boolean deletePinnedNote(String key) {
        return jdbc.sql("DELETE FROM exercise_pinned_notes WHERE exercise_key = :key").param("key", key).update() > 0;
    }

    private static PinnedNoteResponse toPinnedNote(ResultSet rs, int rowNum) throws SQLException {
        return new PinnedNoteResponse(rs.getString("exercise_name"), rs.getString("note"),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
