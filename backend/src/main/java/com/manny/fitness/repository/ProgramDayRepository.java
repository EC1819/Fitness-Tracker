package com.manny.fitness.repository;

import com.manny.fitness.model.ProgramDay;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProgramDayRepository extends JpaRepository<ProgramDay, Long> {

    // LEFT JOIN keeps days that have no exercises, such as rest days.
    @Query("SELECT DISTINCT d FROM ProgramDay d LEFT JOIN FETCH d.exercises e ORDER BY d.dayOfWeek, e.position")
    List<ProgramDay> findAllWithExercises();

    @Query("SELECT DISTINCT d FROM ProgramDay d LEFT JOIN FETCH d.exercises WHERE d.dayOfWeek = :dayOfWeek")
    Optional<ProgramDay> findByDayOfWeekWithExercises(@Param("dayOfWeek") int dayOfWeek);
}
