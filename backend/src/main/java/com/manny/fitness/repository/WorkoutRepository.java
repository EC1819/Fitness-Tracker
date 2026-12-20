package com.manny.fitness.repository;

import com.manny.fitness.model.Workout;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// A workout has two lists, sets and exercises. Joining both in one query would repeat every set once per exercise, so
// each list has its own query. Run both in one transaction, exercises first: Hibernate then returns the same Workout
// objects twice and fills in one list each time.
public interface WorkoutRepository extends JpaRepository<Workout, Long> {

    @Query("SELECT DISTINCT w FROM Workout w LEFT JOIN FETCH w.sets LEFT JOIN FETCH w.programDay ORDER BY w.workoutDate DESC, w.id DESC")
    List<Workout> findAllByOrderByWorkoutDateDescIdDesc();

    @Query("SELECT DISTINCT w FROM Workout w LEFT JOIN FETCH w.exercises")
    List<Workout> findAllWithExercises();

    @Query("SELECT DISTINCT w FROM Workout w LEFT JOIN FETCH w.sets LEFT JOIN FETCH w.programDay "
            + "WHERE w.workoutDate BETWEEN :from AND :to ORDER BY w.workoutDate DESC, w.id DESC")
    List<Workout> findInRange(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("SELECT DISTINCT w FROM Workout w LEFT JOIN FETCH w.exercises WHERE w.workoutDate BETWEEN :from AND :to")
    List<Workout> findInRangeWithExercises(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Override
    @Query("SELECT DISTINCT w FROM Workout w LEFT JOIN FETCH w.sets LEFT JOIN FETCH w.programDay WHERE w.id = :id")
    Optional<Workout> findById(@Param("id") Long id);

    @Query("SELECT DISTINCT w FROM Workout w LEFT JOIN FETCH w.exercises WHERE w.id = :id")
    Optional<Workout> findByIdWithExercises(@Param("id") Long id);

    @Query("SELECT w.id FROM Workout w WHERE w.clientId = :clientId")
    Optional<Long> findIdByClientId(@Param("clientId") UUID clientId);

    // One DELETE, and the database removes the exercises and sets (ON DELETE CASCADE). Without this, Hibernate deletes
    // them row by row, and gets confused when the database has already removed the sets of a deleted exercise.
    @Override
    @Modifying
    @Query("DELETE FROM Workout w WHERE w.id = :id")
    void deleteById(@Param("id") Long id);
}
