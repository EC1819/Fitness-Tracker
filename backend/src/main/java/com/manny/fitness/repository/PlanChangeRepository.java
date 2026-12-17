package com.manny.fitness.repository;

import com.manny.fitness.model.PlanChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PlanChangeRepository extends JpaRepository<PlanChange, Long> {

    @Query("SELECT c FROM PlanChange c LEFT JOIN FETCH c.programDay ORDER BY c.createdAt DESC, c.id DESC")
    List<PlanChange> findAllNewestFirst();
}
