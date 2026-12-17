package com.manny.fitness.repository;

import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.model.PlanChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PlanChangeRepository extends JpaRepository<PlanChange, Long> {

    @Query("SELECT c FROM PlanChange c LEFT JOIN FETCH c.programDay ORDER BY c.createdAt DESC, c.id DESC")
    List<PlanChange> findAllNewestFirst();

    @Query("SELECT c FROM PlanChange c LEFT JOIN FETCH c.programDay WHERE c.status = :status "
            + "ORDER BY c.createdAt DESC, c.id DESC")
    List<PlanChange> findByStatusNewestFirst(@Param("status") ChangeStatus status);

    @Query("SELECT c FROM PlanChange c LEFT JOIN FETCH c.programDay WHERE c.id = :id")
    Optional<PlanChange> findByIdWithDay(@Param("id") Long id);
}
