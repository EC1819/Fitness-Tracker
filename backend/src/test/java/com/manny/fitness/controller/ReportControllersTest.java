package com.manny.fitness.controller;

import com.manny.fitness.dto.BestSetRow;
import com.manny.fitness.dto.ClimbProgressRow;
import com.manny.fitness.dto.PyramidRow;
import com.manny.fitness.exception.GlobalExceptionHandler;
import com.manny.fitness.service.ClimbReportService;
import com.manny.fitness.service.ExerciseReportService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Checks the URLs and the JSON field names of the three report endpoints. The services are mocks, so no database
// is used. The SQL itself is tested in ClimbReportServiceTest and ExerciseReportServiceTest.
class ReportControllersTest {

    private final ClimbReportService climbReports = mock(ClimbReportService.class);
    private final ExerciseReportService exerciseReports = mock(ExerciseReportService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ClimbReportController(climbReports), new ExerciseReportController(exerciseReports))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void pyramidReturnsGradeLabelsAndSendCounts() throws Exception {
        when(climbReports.pyramid()).thenReturn(List.of(new PyramidRow("VB", 1), new PyramidRow("V3", 4)));

        mockMvc.perform(get("/api/climbs/pyramid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].climbingGrade").value("VB"))
                .andExpect(jsonPath("$[0].totalSends").value(1))
                .andExpect(jsonPath("$[1].climbingGrade").value("V3"))
                .andExpect(jsonPath("$[1].totalSends").value(4));
    }

    @Test
    void anEmptyPyramidIsAnEmptyList() throws Exception {
        when(climbReports.pyramid()).thenReturn(List.of());

        mockMvc.perform(get("/api/climbs/pyramid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void progressReturnsDatesAndGradeNumbersAndNullsBeforeTheFirstSend() throws Exception {
        when(climbReports.progress()).thenReturn(List.of(
                new ClimbProgressRow(LocalDate.of(2001, 3, 1), null, null),
                new ClimbProgressRow(LocalDate.of(2001, 3, 2), -1, -1),
                new ClimbProgressRow(LocalDate.of(2001, 3, 3), 2, 2),
                new ClimbProgressRow(LocalDate.of(2001, 3, 4), 1, 2)));

        mockMvc.perform(get("/api/climbs/progress"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].sessionDate").value("2001-03-01"))
                .andExpect(jsonPath("$[0].hardestSend").isEmpty())
                .andExpect(jsonPath("$[0].bestSoFar").isEmpty())
                .andExpect(jsonPath("$[1].hardestSend").value(-1))   // a sent VB is -1, not null
                .andExpect(jsonPath("$[1].bestSoFar").value(-1))
                .andExpect(jsonPath("$[3].hardestSend").value(1))
                .andExpect(jsonPath("$[3].bestSoFar").value(2));
    }

    @Test
    void bestSetsReturnsOneRowPerExercise() throws Exception {
        when(exerciseReports.bestSets()).thenReturn(List.of(
                new BestSetRow("Bench press", new BigDecimal("185.50"), 5, LocalDate.of(2001, 3, 4)),
                new BestSetRow("Squat", new BigDecimal("225.00"), 3, LocalDate.of(2001, 3, 2))));

        mockMvc.perform(get("/api/exercises/best-sets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].exerciseName").value("Bench press"))
                .andExpect(jsonPath("$[0].weightLbs").value(185.5))
                .andExpect(jsonPath("$[0].reps").value(5))
                .andExpect(jsonPath("$[0].workoutDate").value("2001-03-04"))
                .andExpect(jsonPath("$[1].exerciseName").value("Squat"));
    }
}
