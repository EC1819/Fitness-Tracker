package com.manny.fitness.controller;

import com.manny.fitness.dto.WeeklySummaryResponse;
import com.manny.fitness.dto.WeeklySummaryResponse.CheckIn;
import com.manny.fitness.dto.WeeklySummaryResponse.Climbing;
import com.manny.fitness.dto.WeeklySummaryResponse.LiftDay;
import com.manny.fitness.dto.WeeklySummaryResponse.OtherWorkout;
import com.manny.fitness.dto.WeeklySummaryResponse.Sets;
import com.manny.fitness.dto.WeeklyCheckInRequest;
import com.manny.fitness.exception.GlobalExceptionHandler;
import com.manny.fitness.model.WeeklyCheckIn;
import com.manny.fitness.model.WorkoutSource;
import com.manny.fitness.service.WeeklyCheckInService;
import com.manny.fitness.service.WeeklyCheckInService.SavedCheckIn;
import com.manny.fitness.service.WeeklySummaryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks the request rules and the JSON shape. The service is a mock, so no database is used.
// The SQL itself is tested in WeeklySummaryServiceTest.
class WeeklyCheckInControllerTest {

    private static final LocalDate MONDAY = LocalDate.of(2026, 3, 2);

    private final WeeklySummaryService service = mock(WeeklySummaryService.class);
    private final WeeklyCheckInService checkInService = mock(WeeklyCheckInService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new WeeklyCheckInController(service, checkInService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void aMondayReturnsTheFourSections() throws Exception {
        when(service.getSummary(MONDAY)).thenReturn(new WeeklySummaryResponse(
                MONDAY, LocalDate.of(2026, 3, 8),
                List.of(new LiftDay(1, "Lift 1", MONDAY, MONDAY, "done"),
                        new LiftDay(3, "Lift 2", LocalDate.of(2026, 3, 4), null, "missed")),
                new Sets(10, 7),
                new Climbing(2, 5, 3, 1, 4),
                new CheckIn(MONDAY, new BigDecimal("179.25"), new BigDecimal("32.00"), "Felt good",
                        new BigDecimal("-1.25")),
                LocalDate.of(2026, 1, 5),
                List.of(new OtherWorkout(12, LocalDate.of(2026, 3, 3), WorkoutSource.APP, 3, 9, true))));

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
                .andExpect(jsonPath("$.checkIn.weightChange").value(-1.25))
                .andExpect(jsonPath("$.planStartDate").value("2026-01-05"))
                .andExpect(jsonPath("$.otherWorkouts.length()").value(1))
                .andExpect(jsonPath("$.otherWorkouts[0].id").value(12))
                .andExpect(jsonPath("$.otherWorkouts[0].date").value("2026-03-03"))
                .andExpect(jsonPath("$.otherWorkouts[0].source").value("APP"))
                .andExpect(jsonPath("$.otherWorkouts[0].exerciseCount").value(3))
                .andExpect(jsonPath("$.otherWorkouts[0].setCount").value(9))
                .andExpect(jsonPath("$.otherWorkouts[0].countsTowardSets").value(true))
                .andExpect(jsonPath("$.otherWorkouts[0].notes").doesNotExist());
    }

    @Test
    void aMissingCheckInAndNoSendsAreNullInTheJson() throws Exception {
        when(service.getSummary(MONDAY)).thenReturn(new WeeklySummaryResponse(
                MONDAY, LocalDate.of(2026, 3, 8), List.of(), new Sets(0, 0), new Climbing(0, 0, 0, 0, null), null,
                LocalDate.of(2026, 1, 5), List.of()));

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

    // ---------- PUT /api/check-ins/{weekStart} ----------

    private static final String FULL_BODY = """
            {"averageWeightLbs": 179.25, "waistInches": 32.0, "notes": "Felt good"}""";

    // Sends a JSON PUT to the check-in URL for that week.
    private ResultActions putJson(String weekStart, String body) throws Exception {
        return mockMvc.perform(put("/api/check-ins/" + weekStart).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void aNewCheckInIs201AndReturnsTheSavedCheckIn() throws Exception {
        WeeklyCheckIn saved = new WeeklyCheckIn(MONDAY, new BigDecimal("179.25"), new BigDecimal("32.00"), "Felt good");
        when(checkInService.save(eq(MONDAY), any())).thenReturn(new SavedCheckIn(saved, true));

        putJson("2026-03-02", FULL_BODY)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.weekStart").value("2026-03-02"))
                .andExpect(jsonPath("$.averageWeightLbs").value(179.25))
                .andExpect(jsonPath("$.waistInches").value(32.0))
                .andExpect(jsonPath("$.notes").value("Felt good"))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    void anExistingCheckInIs200() throws Exception {
        WeeklyCheckIn saved = new WeeklyCheckIn(MONDAY, new BigDecimal("179.25"), null, null);
        when(checkInService.save(eq(MONDAY), any())).thenReturn(new SavedCheckIn(saved, false));

        putJson("2026-03-02", FULL_BODY).andExpect(status().isOk());
    }

    @Test
    void theBodyIsPassedToTheServiceAndEveryFieldIsOptional() throws Exception {
        WeeklyCheckIn saved = new WeeklyCheckIn(MONDAY, null, null, null);
        when(checkInService.save(eq(MONDAY), any())).thenReturn(new SavedCheckIn(saved, true));

        putJson("2026-03-02", "{}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.averageWeightLbs").isEmpty())
                .andExpect(jsonPath("$.waistInches").isEmpty())
                .andExpect(jsonPath("$.notes").isEmpty());

        ArgumentCaptor<WeeklyCheckInRequest> captor = ArgumentCaptor.forClass(WeeklyCheckInRequest.class);
        verify(checkInService).save(eq(MONDAY), captor.capture());
        assertNull(captor.getValue().averageWeightLbs());
    }

    @Test
    void aSavedDecimalReachesTheService() throws Exception {
        WeeklyCheckIn saved = new WeeklyCheckIn(MONDAY, new BigDecimal("179.25"), new BigDecimal("32.00"), "Felt good");
        when(checkInService.save(eq(MONDAY), any())).thenReturn(new SavedCheckIn(saved, true));

        putJson("2026-03-02", FULL_BODY).andExpect(status().isCreated());

        ArgumentCaptor<WeeklyCheckInRequest> captor = ArgumentCaptor.forClass(WeeklyCheckInRequest.class);
        verify(checkInService).save(eq(MONDAY), captor.capture());
        assertEquals(0, new BigDecimal("179.25").compareTo(captor.getValue().averageWeightLbs()));
        assertEquals("Felt good", captor.getValue().notes());
    }

    @Test
    void putOnADateThatIsNotAMondayIs400() throws Exception {
        putJson("2026-03-03", FULL_BODY).andExpect(status().isBadRequest());

        verifyNoInteractions(checkInService);
    }

    @Test
    void putOnAnInvalidDateIs400() throws Exception {
        putJson("banana", FULL_BODY).andExpect(status().isBadRequest());
        putJson("weekly", FULL_BODY).andExpect(status().isBadRequest());

        verifyNoInteractions(checkInService);
    }

    @Test
    void aWeightOfZeroOrLessIs400() throws Exception {
        putJson("2026-03-02", "{\"averageWeightLbs\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.averageWeightLbs").exists());
        putJson("2026-03-02", "{\"averageWeightLbs\": -5}").andExpect(status().isBadRequest());

        verifyNoInteractions(checkInService);
    }

    @Test
    void aWaistOfZeroOrLessIs400() throws Exception {
        putJson("2026-03-02", "{\"waistInches\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.waistInches").exists());
        putJson("2026-03-02", "{\"waistInches\": -1.5}").andExpect(status().isBadRequest());

        verifyNoInteractions(checkInService);
    }

    @Test
    void aNumberTooBigOrTooPreciseForTheColumnIs400() throws Exception {
        putJson("2026-03-02", "{\"averageWeightLbs\": 1000}").andExpect(status().isBadRequest());
        putJson("2026-03-02", "{\"waistInches\": 179.256}").andExpect(status().isBadRequest());

        verifyNoInteractions(checkInService);
    }

    @Test
    void aMissingBodyIs400() throws Exception {
        mockMvc.perform(put("/api/check-ins/2026-03-02")).andExpect(status().isBadRequest());

        verifyNoInteractions(checkInService);
    }
}
