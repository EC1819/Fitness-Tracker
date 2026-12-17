package com.manny.fitness.controller;

import com.manny.fitness.exception.ConflictException;
import com.manny.fitness.exception.GlobalExceptionHandler;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.service.ProgramService;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks status codes and error bodies. MockMvc sends fake HTTP requests to one controller,
// with no server, database or login.
class ProposalControllerTest {

    private final ProgramService service = mock(ProgramService.class);
    private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new ProposalController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void approvingOrRejectingAMissingProposalIs404() throws Exception {
        when(service.approve(9L)).thenReturn(Optional.empty());
        when(service.reject(9L)).thenReturn(Optional.empty());

        mockMvc.perform(post("/api/program/proposals/9/approve")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/program/proposals/9/reject")).andExpect(status().isNotFound());
    }

    @Test
    void aConflictIs409WithItsMessage() throws Exception {
        when(service.approve(5L)).thenThrow(new ConflictException("This proposal was already approved."));

        mockMvc.perform(post("/api/program/proposals/5/approve"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("This proposal was already approved."));
    }

    @Test
    void aSimultaneousChangeIsAlso409() throws Exception {
        when(service.reject(5L)).thenThrow(new OptimisticLockingFailureException("version did not match"));

        mockMvc.perform(post("/api/program/proposals/5/reject"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void anInvalidPlanIs400AndNothingIsSaved() throws Exception {
        String body = """
                {"dayOfWeek": 1, "proposedBy": "CLAUDE", "plan": {"sessionType": "LIFT", "name": "", "exercises": [
                  {"position": 1, "exerciseName": "Squat", "sets": 3, "repMin": 10, "repMax": 6,
                   "rirMin": 1, "rirMax": 2}]}}""";

        mockMvc.perform(post("/api/program/proposals").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$['plan.name']").exists())
                .andExpect(jsonPath("$['plan.exercises[0].repRangeValid']").exists());

        verifyNoInteractions(service);
    }

    @Test
    void listingDefaultsToProposed() throws Exception {
        mockMvc.perform(get("/api/program/proposals")).andExpect(status().isOk());

        verify(service).getProposals(ChangeStatus.PROPOSED);
    }
}
