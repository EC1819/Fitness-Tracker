package com.manny.fitness.service;

import com.manny.fitness.dto.WeeklyCheckInRequest;
import com.manny.fitness.dto.WeeklySummaryResponse.CheckIn;
import com.manny.fitness.service.WeeklyCheckInService.SavedCheckIn;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

// Saves check-ins to a real PostgreSQL, then reads the table back with plain SQL. Like WeeklySummaryServiceTest it
// builds its own schema and drops it afterwards, so it never touches your real data.
// WeeklySummaryService uses table names with no schema, so the connection's search_path points at the test schema.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + WeeklyCheckInServiceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + WeeklyCheckInServiceTest.SCHEMA,
        "spring.datasource.hikari.connection-init-sql=SET search_path TO " + WeeklyCheckInServiceTest.SCHEMA
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class WeeklyCheckInServiceTest {

    static final String SCHEMA = "weekly_checkin_save_test";

    private static final LocalDate WEEK = LocalDate.of(2026, 3, 2);           // Monday
    private static final LocalDate PREVIOUS_WEEK = LocalDate.of(2026, 2, 23); // Monday

    @Autowired
    private WeeklyCheckInService service;

    @Autowired
    private WeeklySummaryService summaryService;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTable() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".weekly_checkins");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void theFirstSaveCreatesTheRow() {
        SavedCheckIn saved = service.save(WEEK, request("179.25", "32.00", "Felt good"));

        assertTrue(saved.created());
        assertEquals(1, rowCount());
        assertEquals(WEEK, saved.checkIn().getWeekStart());
        assertEquals(0, new BigDecimal("179.25").compareTo(saved.checkIn().getAverageWeightLbs()));
        assertEquals("Felt good", stringColumn("notes", WEEK));
        assertEquals(saved.checkIn().getCreatedAt(), saved.checkIn().getUpdatedAt());
    }

    @Test
    void theReturnedTimestampsMatchWhatTheDatabaseStored() {
        SavedCheckIn saved = service.save(WEEK, request("179.25", null, null));

        assertEquals(saved.checkIn().getCreatedAt(), instantColumn("created_at", WEEK));
        assertEquals(saved.checkIn().getUpdatedAt(), instantColumn("updated_at", WEEK));
    }

    @Test
    void aSecondSaveForTheSameWeekUpdatesTheRowAndKeepsCreatedAt() {
        SavedCheckIn first = service.save(WEEK, request("179.25", "32.00", "First"));
        Instant createdAt = instantColumn("created_at", WEEK);
        Instant firstUpdatedAt = instantColumn("updated_at", WEEK);

        SavedCheckIn second = service.save(WEEK, request("178.50", "31.50", "Second"));

        assertFalse(second.created());
        assertEquals(1, rowCount());
        assertEquals(first.checkIn().getId(), second.checkIn().getId());
        assertEquals("Second", stringColumn("notes", WEEK));
        assertEquals(0, new BigDecimal("178.50").compareTo(second.checkIn().getAverageWeightLbs()));

        assertEquals(createdAt, instantColumn("created_at", WEEK), "created_at must never change");
        assertEquals(createdAt, second.checkIn().getCreatedAt());
        assertTrue(instantColumn("updated_at", WEEK).isAfter(firstUpdatedAt), "updated_at must move forward");
        assertEquals(second.checkIn().getUpdatedAt(), instantColumn("updated_at", WEEK));
    }

    @Test
    void anUpdateReplacesEverythingSoAnOmittedFieldBecomesNull() {
        service.save(WEEK, request("179.25", "32.00", "First"));

        SavedCheckIn second = service.save(WEEK, request("178.50", null, null));

        assertNull(second.checkIn().getWaistInches());
        assertNull(second.checkIn().getNotes());
        assertNull(stringColumn("notes", WEEK));
        assertNull(jdbc.queryForObject("SELECT waist_inches FROM " + SCHEMA + ".weekly_checkins", BigDecimal.class));
    }

    @Test
    void aMergeKeepsTheFieldsThatWereLeftOut() {
        service.save(WEEK, request("179.25", "32.00", "First"));

        SavedCheckIn merged = service.merge(WEEK, request("178.50", null, null));

        assertFalse(merged.created());
        assertEquals(1, rowCount());
        assertEquals("First", stringColumn("notes", WEEK));
        assertEquals(new BigDecimal("178.50"), summaryService.getSummary(WEEK).checkIn().averageWeightLbs());
        assertEquals(new BigDecimal("32.00"), summaryService.getSummary(WEEK).checkIn().waistInches());
    }

    @Test
    void aMergeForANewWeekCreatesIt() {
        SavedCheckIn merged = service.merge(WEEK, request(null, null, "Only notes"));

        assertTrue(merged.created());
        assertEquals("Only notes", stringColumn("notes", WEEK));
        assertNull(merged.checkIn().getAverageWeightLbs());
    }

    @Test
    void anEmptyCheckInCanBeSaved() {
        SavedCheckIn saved = service.save(WEEK, request(null, null, null));

        assertTrue(saved.created());
        assertEquals(1, rowCount());
    }

    @Test
    void differentWeeksAreSeparateRows() {
        service.save(WEEK, request("179.25", null, null));
        SavedCheckIn other = service.save(PREVIOUS_WEEK, request("180.50", null, null));

        assertTrue(other.created());
        assertEquals(2, rowCount());
    }

    @Test
    void theWeeklyReportShowsWeightChangeAfterTwoSavedWeeks() {
        service.save(PREVIOUS_WEEK, request("180.50", "32.50", null));
        service.save(WEEK, request("179.25", "32.00", "Felt strong"));

        CheckIn checkIn = summaryService.getSummary(WEEK).checkIn();

        assertNotNull(checkIn);
        assertEquals(new BigDecimal("179.25"), checkIn.averageWeightLbs());
        assertEquals("Felt strong", checkIn.notes());
        assertEquals(new BigDecimal("-1.25"), checkIn.weightChange());
    }

    @Test
    void theWeeklyReportSeesAnUpdatedWeight() {
        service.save(PREVIOUS_WEEK, request("180.50", null, null));
        service.save(WEEK, request("179.25", null, null));
        service.save(WEEK, request("181.00", null, null));

        assertEquals(new BigDecimal("0.50"), summaryService.getSummary(WEEK).checkIn().weightChange());
    }

    // ---------- helpers ----------

    private static WeeklyCheckInRequest request(String weight, String waist, String notes) {
        return new WeeklyCheckInRequest(weight == null ? null : new BigDecimal(weight),
                waist == null ? null : new BigDecimal(waist), notes);
    }

    private int rowCount() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + SCHEMA + ".weekly_checkins", Integer.class);
    }

    private String stringColumn(String column, LocalDate weekStart) {
        return jdbc.queryForObject("SELECT " + column + " FROM " + SCHEMA + ".weekly_checkins WHERE week_start = ?",
                String.class, weekStart);
    }

    private Instant instantColumn(String column, LocalDate weekStart) {
        return jdbc.queryForObject("SELECT " + column + " FROM " + SCHEMA + ".weekly_checkins WHERE week_start = ?",
                (rs, rowNum) -> rs.getObject(1, OffsetDateTime.class).toInstant(), weekStart);
    }
}
