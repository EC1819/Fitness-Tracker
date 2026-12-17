package com.manny.fitness.repository;

import com.manny.fitness.model.WeeklyCheckIn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface WeeklyCheckInRepository extends JpaRepository<WeeklyCheckIn, Long> {

    // Spring Data builds the query from the method name: SELECT ... WHERE week_start = ?
    // Optional because there may be no check-in for that week yet.
    Optional<WeeklyCheckIn> findByWeekStart(LocalDate weekStart);
}
