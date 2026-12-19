package com.manny.fitness.repository;

import com.manny.fitness.dto.ExerciseSetRequest;
import com.manny.fitness.dto.WorkoutRequest;
import com.manny.fitness.model.ExerciseSet;
import com.manny.fitness.model.PlannedExercise;
import com.manny.fitness.model.ProgramDay;
import com.manny.fitness.model.SessionType;
import com.manny.fitness.model.Workout;
import com.manny.fitness.service.WorkoutService;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Saves to a real PostgreSQL and reads back outside any transaction, which is how the controllers read.
// It uses its own schema, so your saved workouts and plan are never touched.
@SpringBootTest(properties = {
        "spring.flyway.default-schema=" + PlanPersistenceTest.SCHEMA,
        "spring.jpa.properties.hibernate.default_schema=" + PlanPersistenceTest.SCHEMA,
        "spring.jpa.properties.hibernate.generate_statistics=true"
})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PlanPersistenceTest {

    static final String SCHEMA = "plan_persistence_test";

    @Autowired
    private WorkoutService workoutService;

    @Autowired
    private WorkoutRepository workoutRepository;

    @Autowired
    private ProgramDayRepository programDayRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyTheTestSchema() {
        jdbc.execute("TRUNCATE " + SCHEMA + ".workouts, " + SCHEMA + ".program_days CASCADE");
    }

    @AfterAll
    void dropSchema() {
        jdbc.execute("DROP SCHEMA IF EXISTS " + SCHEMA + " CASCADE");
    }

    @Test
    void aWorkoutWithoutAPlanIsSavedAndReadWithNulls() {
        Long id = workoutService.createWorkout(new WorkoutRequest(null, LocalDate.of(2026, 12, 14), null, null, null,
                "unplanned", List.of(new ExerciseSetRequest("Bench", 1, 8, BigDecimal.valueOf(135))), null)).workout().getId();

        Workout found = workoutService.getWorkoutById(id).orElseThrow();

        assertNull(found.getProgramDay());
        assertEquals("Bench", found.getSets().get(0).getExerciseName());
        assertNull(found.getSets().get(0).getRepsLeft());
    }

    @Test
    void programDayAndRepsLeftAreSavedAndReadWithoutLazyErrors() {
        ProgramDay day = programDayRepository.save(new ProgramDay(1, SessionType.LIFT, "Legs", null, null));
        Long id = workoutRepository.save(plannedWorkout(day, 2)).getId();

        Workout found = workoutService.getWorkoutById(id).orElseThrow();

        // getName() would throw LazyInitializationException if the day had not been fetched.
        assertEquals("Legs", found.getProgramDay().getName());
        assertEquals(2, found.getSets().get(0).getRepsLeft());
    }

    // One for the exercises and one for the sets, however many workouts there are.
    @Test
    void listingWorkoutsUsesTwoStatements() {
        ProgramDay monday = programDayRepository.save(new ProgramDay(1, SessionType.LIFT, "Legs", null, null));
        ProgramDay friday = programDayRepository.save(new ProgramDay(5, SessionType.LIFT, "Pull", null, null));
        workoutRepository.save(plannedWorkout(monday, 1));
        workoutRepository.save(plannedWorkout(friday, 0));
        Statistics statistics = freshStatistics();

        List<Workout> workouts = workoutService.getAllWorkouts();

        assertEquals(2, workouts.size());
        workouts.forEach(workout -> {
            assertNotNull(workout.getProgramDay().getName());
            assertEquals(1, workout.getSets().size());
        });
        assertEquals(2, statistics.getPrepareStatementCount());
    }

    @Test
    void readingTheProgramUsesOneStatementHoweverManyDaysThereAre() {
        for (int dayOfWeek = 1; dayOfWeek <= 3; dayOfWeek++) {
            ProgramDay day = new ProgramDay(dayOfWeek, SessionType.LIFT, "Day " + dayOfWeek, null, null);
            day.addExercise(new PlannedExercise(1, "Squat", 3, 5, 8, 1, 2, null));
            day.addExercise(new PlannedExercise(2, "Lunge", 3, 8, 10, 1, 2, null));
            programDayRepository.save(day);
        }
        Statistics statistics = freshStatistics();

        List<ProgramDay> program = programDayRepository.findAllWithExercises();

        assertEquals(3, program.size());
        program.forEach(day -> assertEquals(2, day.getExercises().size()));
        assertEquals(1, statistics.getPrepareStatementCount());
    }

    private Workout plannedWorkout(ProgramDay day, int repsLeft) {
        Workout workout = new Workout(LocalDate.of(2026, 12, 14), "planned");
        workout.setProgramDay(day);
        ExerciseSet set = new ExerciseSet("Squat", 1, 8, BigDecimal.valueOf(185));
        set.setRepsLeft(repsLeft);
        workout.addSet(set);
        return workout;
    }

    private Statistics freshStatistics() {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        return statistics;
    }
}
