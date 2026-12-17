package com.manny.fitness.controller;

import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.CheckIn;
import com.manny.fitness.dto.WeeklySummaryResponse.Climbing;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.dto.WeeklySummaryResponse.Sets;
import com.manny.fitness.service.WeeklySummaryService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks the request rules and the JSON shape. The service is a mock, so no database is used.
// The SQL itself is tested in WeeklySummaryServiceTest.
class WeeklyCheckInControllerTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

    private final WeeklySummaryService service = mock(WeeklySummaryService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new WeeklyCheckInController(service)).build();

    @Test
    void aMondayReturnsTheFourSections() throws Exception {
        when(service.getSummary(MONDAY)).thenReturn(new WeeklySummaryResponse(
                MONDAY, LocalDate.of(2026, 3, 8),
                List.of(new LiftDay(1, "Lift 1", MONDAY, MONDAY, "done"),
                        new LiftDay(3, "Lift 2", LocalDate.of(2026, 3, 4), null, "missed")),
                new Sets(10, 7),
                new Climbing(2, 5, 3, 1, 4),
                new CheckIn(MONDAY, new BigDecimal("179.25"), new BigDecimal("32.00"), "Felt good",
                        new BigDecimal("-1.25"))));

        mockMvc.perform(get("/api/check-ins/weekly").param("weekStart", "2026-03-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weekStart").value("2026-03-02"))
                .andExpect(jsonPath("$.weekEnd").value("2026-03-08"))
                .andExpect(jsonPath("$.lifts.length()").value(2))
                .andExpect(jsonPath("$.lifts[0].status").value("done"))
                .andExpect(jsonPath("$.lifts[0].workoutDate").value("2026-03-02"))
                .andExpect(jsonPath("$.lifts[1].status").value("missed"))
                .andExpect(jsonPath("$.lifts[1].workoutDate").doesNotExist())
                .andExpect(jsonPath("$.sets.plannedSets").value(10))
                .andExpect(jsonPath("$.sets.doneSets").value(7))
                .andExpect(jsonPath("$.climbing.sessions").value(2))
                .andExpect(jsonPath("$.climbing.climbs").value(5))
                .andExpect(jsonPath("$.climbing.sends").value(3))
                .andExpect(jsonPath("$.climbing.flashes").value(1))
                .andExpect(jsonPath("$.climbing.hardestSend").value(4))
                .andExpect(jsonPath("$.checkIn.averageWeightLbs").value(179.25))
                .andExpect(jsonPath("$.checkIn.waistInches").value(32.0))
                .andExpect(jsonPath("$.checkIn.notes").value("Felt good"))
                .andExpect(jsonPath("$.checkIn.weightChange").value(-1.25));
    }

    @Test
    void aMissingCheckInAndNoSendsAreNullInTheJson() throws Exception {
        when(service.getSummary(MONDAY)).thenReturn(new WeeklySummaryResponse(
                MONDAY, LocalDate.of(2026, 3, 8), List.of(), new Sets(0, 0), new Climbing(0, 0, 0, 0, null), null));

        mockMvc.perform(get("/api/check-ins/weekly").param("weekStart", "2026-03-02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkIn").isEmpty())
                .andExpect(jsonPath("$.climbing.hardestSend").isEmpty())
                .andExpect(jsonPath("$.climbing.sessions").value(0));
    }

    @Test
    void aDateThatIsNotAMondayIs400() throws Exception {
        // 2026-03-03 is a Tuesday.
        mockMvc.perform(get("/api/check-ins/weekly").param("weekStart", "2026-03-03"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void aMissingWeekStartIs400() throws Exception {
        mockMvc.perform(get("/api/check-ins/weekly")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void anInvalidDateIs400() throws Exception {
        mockMvc.perform(get("/api/check-ins/weekly").param("weekStart", "banana"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/check-ins/weekly").param("weekStart", "2026-02-30"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
