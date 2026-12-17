package com.manny.fitness.controller;

import com.manny.fitness.dto.ClimbSessionRequest;
import com.manny.fitness.exception.GlobalExceptionHandler;
import com.manny.fitness.model.Climb;
import com.manny.fitness.model.ClimbSession;
import com.manny.fitness.model.Gym;
import com.manny.fitness.service.ClimbSessionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks the request rules, status codes and JSON shape. The service is a mock, so no database is used.
// What the service does with the database is tested in ClimbSessionServiceTest.
class ClimbSessionControllerTest {

    private static final LocalDate DAY = LocalDate.of(2001, 3, 4);

    private final ClimbSessionService service = mock(ClimbSessionService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ClimbSessionController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    // ---------- helpers ----------

    private ResultActions postJson(String body) throws Exception {
        return mockMvc.perform(post("/api/climb-sessions").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // A body that passes every rule, with one climb that can be swapped for another.
    private static String bodyWithClimb(String climbJson) {
        return """
                {"sessionDate": "2001-03-04", "gym": "BROOKLINE", "climbs": [%s]}""".formatted(climbJson);
    }

    private static ClimbSession savedSession() {
        ClimbSession session = new ClimbSession(DAY, Gym.BROOKLINE, 90, "Felt good");
        session.addClimb(new Climb(2, 1, true));
        session.addClimb(new Climb(-1, 3, false));
        ReflectionTestUtils.setField(session, "id", 7L);
        ReflectionTestUtils.setField(session.getClimbs().get(0), "id", 70L);
        ReflectionTestUtils.setField(session.getClimbs().get(1), "id", 71L);
        return session;
    }

    // ---------- POST /api/climb-sessions ----------

    @Test
    void aValidSessionIs201AndReturnsTheSavedSessionWithItsClimbs() throws Exception {
        when(service.create(any())).thenReturn(savedSession());
        String body = """
                {"sessionDate": "2001-03-04", "gym": "BROOKLINE", "durationMinutes": 90, "notes": "Felt good",
                 "climbs": [{"grade": 2, "attempts": 1, "sent": true}, {"grade": -1, "attempts": 3, "sent": false}]}""";

        postJson(body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.sessionDate").value("2001-03-04"))
                .andExpect(jsonPath("$.gym").value("BROOKLINE"))
                .andExpect(jsonPath("$.durationMinutes").value(90))
                .andExpect(jsonPath("$.notes").value("Felt good"))
                .andExpect(jsonPath("$.climbs.length()").value(2))
                .andExpect(jsonPath("$.climbs[0].id").value(70))
                .andExpect(jsonPath("$.climbs[0].grade").value(2))
                .andExpect(jsonPath("$.climbs[0].attempts").value(1))
                .andExpect(jsonPath("$.climbs[0].sent").value(true))
                .andExpect(jsonPath("$.climbs[1].grade").value(-1))
                .andExpect(jsonPath("$.climbs[1].sent").value(false));
    }

    @Test
    void theBodyIsPassedToTheServiceAsSent() throws Exception {
        when(service.create(any())).thenReturn(savedSession());
        String body = """
                {"sessionDate": "2001-03-04", "gym": "SOUTH_BOSTON", "durationMinutes": 45, "notes": "Slab day",
                 "climbs": [{"grade": 4, "attempts": 2, "sent": true}]}""";

        postJson(body).andExpect(status().isCreated());

        ArgumentCaptor<ClimbSessionRequest> captor = ArgumentCaptor.forClass(ClimbSessionRequest.class);
        verify(service).create(captor.capture());
        ClimbSessionRequest sent = captor.getValue();
        assertEquals(DAY, sent.sessionDate());
        assertEquals(Gym.SOUTH_BOSTON, sent.gym());
        assertEquals(45, sent.durationMinutes());
        assertEquals("Slab day", sent.notes());
        assertEquals(1, sent.climbs().size());
        assertEquals(4, sent.climbs().get(0).grade());
        assertEquals(2, sent.climbs().get(0).attempts());
        assertTrue(sent.climbs().get(0).sent());
    }

    @Test
    void aSessionWithZeroClimbsIsAllowedWhetherClimbsIsEmptyOrLeftOut() throws Exception {
        when(service.create(any())).thenReturn(new ClimbSession(DAY, Gym.BROOKLINE, null, null));

        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"climbs\": []}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.climbs.length()").value(0));
        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\"}")
                .andExpect(status().isCreated());

        ArgumentCaptor<ClimbSessionRequest> captor = ArgumentCaptor.forClass(ClimbSessionRequest.class);
        verify(service, times(2)).create(captor.capture());
        // A missing "climbs" is turned into an empty list, never null.
        captor.getAllValues().forEach(request -> assertEquals(List.of(), request.climbs()));
    }

    @Test
    void durationAndNotesAreOptionalAndComeBackNull() throws Exception {
        when(service.create(any())).thenReturn(new ClimbSession(DAY, Gym.BROOKLINE, null, null));

        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.durationMinutes").isEmpty())
                .andExpect(jsonPath("$.notes").isEmpty());
    }

    @Test
    void sentLeftOutOrNullMeansNotSent() throws Exception {
        // Jackson 3 refuses a missing primitive boolean, so ClimbRequest uses a Boolean that defaults to false.
        when(service.create(any())).thenReturn(savedSession());

        postJson(bodyWithClimb("{\"grade\": 3, \"attempts\": 2}")).andExpect(status().isCreated());
        postJson(bodyWithClimb("{\"grade\": 3, \"attempts\": 2, \"sent\": null}")).andExpect(status().isCreated());

        ArgumentCaptor<ClimbSessionRequest> captor = ArgumentCaptor.forClass(ClimbSessionRequest.class);
        verify(service, times(2)).create(captor.capture());
        captor.getAllValues().forEach(request -> assertFalse(request.climbs().get(0).sent()));
    }

    @Test
    void aMissingSessionDateIs400BecauseTheServerClockIsNeverUsed() throws Exception {
        postJson("{\"gym\": \"BROOKLINE\", \"climbs\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.sessionDate").exists());
        postJson("{\"sessionDate\": null, \"gym\": \"BROOKLINE\"}").andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void aMissingGymIs400() throws Exception {
        postJson("{\"sessionDate\": \"2001-03-04\", \"climbs\": []}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.gym").exists());

        verifyNoInteractions(service);
    }

    @Test
    void aGymThatIsNotInTheListIs400() throws Exception {
        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"MOON\"}").andExpect(status().isBadRequest());
        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"brookline\"}").andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void aBadOrImpossibleDateIs400() throws Exception {
        postJson("{\"sessionDate\": \"banana\", \"gym\": \"BROOKLINE\"}").andExpect(status().isBadRequest());
        postJson("{\"sessionDate\": \"2001-02-30\", \"gym\": \"BROOKLINE\"}").andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void aDurationOfZeroOrLessIs400ButOneMinuteIsFine() throws Exception {
        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"durationMinutes\": 0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.durationMinutes").exists());
        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"durationMinutes\": -30}")
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);

        when(service.create(any())).thenReturn(savedSession());
        postJson("{\"sessionDate\": \"2001-03-04\", \"gym\": \"BROOKLINE\", \"durationMinutes\": 1}")
                .andExpect(status().isCreated());
    }

    @Test
    void aGradeOutsideMinusOneToSeventeenIs400() throws Exception {
        postJson(bodyWithClimb("{\"grade\": -2, \"attempts\": 1, \"sent\": true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['climbs[0].grade']").exists());
        postJson(bodyWithClimb("{\"grade\": 18, \"attempts\": 1, \"sent\": true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['climbs[0].grade']").exists());

        verifyNoInteractions(service);
    }

    @Test
    void theLowestAndHighestGradesAreAccepted() throws Exception {
        when(service.create(any())).thenReturn(savedSession());

        postJson(bodyWithClimb("{\"grade\": -1, \"attempts\": 1, \"sent\": true}")).andExpect(status().isCreated());
        postJson(bodyWithClimb("{\"grade\": 17, \"attempts\": 1, \"sent\": true}")).andExpect(status().isCreated());
    }

    @Test
    void aMissingGradeIs400() throws Exception {
        postJson(bodyWithClimb("{\"attempts\": 1, \"sent\": true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['climbs[0].grade']").exists());

        verifyNoInteractions(service);
    }

    @Test
    void attemptsBelowOneIs400() throws Exception {
        postJson(bodyWithClimb("{\"grade\": 3, \"attempts\": 0, \"sent\": false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['climbs[0].attempts']").exists());
        postJson(bodyWithClimb("{\"grade\": 3, \"attempts\": -2, \"sent\": false}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);

        when(service.create(any())).thenReturn(savedSession());
        postJson(bodyWithClimb("{\"grade\": 3, \"attempts\": 1, \"sent\": false}")).andExpect(status().isCreated());
    }

    @Test
    void aMissingAttemptsIs400() throws Exception {
        postJson(bodyWithClimb("{\"grade\": 3, \"sent\": true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['climbs[0].attempts']").exists());

        verifyNoInteractions(service);
    }

    @Test
    void theErrorNamesTheClimbThatBrokeTheRule() throws Exception {
        String body = bodyWithClimb("{\"grade\": 3, \"attempts\": 1}, {\"grade\": 99, \"attempts\": 1}");

        postJson(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['climbs[1].grade']").exists())
                .andExpect(jsonPath("$['climbs[0].grade']").doesNotExist());

        verifyNoInteractions(service);
    }

    @Test
    void aNullClimbInTheListIs400NotAServerError() throws Exception {
        postJson(bodyWithClimb("null")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void aMissingOrBrokenBodyIs400() throws Exception {
        mockMvc.perform(post("/api/climb-sessions")).andExpect(status().isBadRequest());
        postJson("{not json").andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    // ---------- GET /api/climb-sessions?from=&to= ----------

    @Test
    void listingReturnsTheSessionsWithTheirClimbsInTheServiceOrder() throws Exception {
        ClimbSession newer = savedSession();
        ClimbSession older = new ClimbSession(LocalDate.of(2001, 3, 1), Gym.SOUTH_BOSTON, null, null);
        ReflectionTestUtils.setField(older, "id", 3L);
        when(service.findInRange(LocalDate.of(2001, 3, 1), DAY)).thenReturn(List.of(newer, older));

        mockMvc.perform(get("/api/climb-sessions").param("from", "2001-03-01").param("to", "2001-03-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].climbs.length()").value(2))
                .andExpect(jsonPath("$[0].climbs[0].grade").value(2))
                .andExpect(jsonPath("$[1].id").value(3))
                .andExpect(jsonPath("$[1].gym").value("SOUTH_BOSTON"))
                .andExpect(jsonPath("$[1].climbs.length()").value(0));
    }

    @Test
    void anEmptyRangeIsAnEmptyListNotAnError() throws Exception {
        when(service.findInRange(any(), any())).thenReturn(List.of());

        mockMvc.perform(get("/api/climb-sessions").param("from", "2001-03-01").param("to", "2001-03-04"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void fromEqualToToIsASingleDayAndAllowed() throws Exception {
        when(service.findInRange(DAY, DAY)).thenReturn(List.of());

        mockMvc.perform(get("/api/climb-sessions").param("from", "2001-03-04").param("to", "2001-03-04"))
                .andExpect(status().isOk());

        verify(service).findInRange(DAY, DAY);
    }

    @Test
    void fromAfterToIs400AndTheServiceIsNotCalled() throws Exception {
        mockMvc.perform(get("/api/climb-sessions").param("from", "2001-03-05").param("to", "2001-03-04"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void bothDatesAreRequired() throws Exception {
        mockMvc.perform(get("/api/climb-sessions")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/climb-sessions").param("from", "2001-03-01")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/climb-sessions").param("to", "2001-03-04")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    @Test
    void aBadDateInTheQueryIs400() throws Exception {
        mockMvc.perform(get("/api/climb-sessions").param("from", "banana").param("to", "2001-03-04"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/climb-sessions").param("from", "2001-03-01").param("to", "2001-02-30"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }

    // ---------- DELETE /api/climb-sessions/{id} ----------

    @Test
    void deletingAnExistingSessionIs204WithNoBody() throws Exception {
        when(service.delete(5L)).thenReturn(true);

        mockMvc.perform(delete("/api/climb-sessions/5"))
                .andExpect(status().isNoContent())
                .andExpect(result -> assertEquals("", result.getResponse().getContentAsString()));
    }

    @Test
    void deletingASessionThatDoesNotExistIs404() throws Exception {
        when(service.delete(5L)).thenReturn(false);

        mockMvc.perform(delete("/api/climb-sessions/5")).andExpect(status().isNotFound());
    }

    @Test
    void anIdThatIsNotANumberIs400() throws Exception {
        mockMvc.perform(delete("/api/climb-sessions/abc")).andExpect(status().isBadRequest());

        verifyNoInteractions(service);
    }
}
