package com.neongym.repository;

import com.neongym.entity.MembershipPlan;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipPlanRepository extends JpaRepository<MembershipPlan, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    /** Planes ordenados por duración y nombre; {@code active = null} devuelve todos. */
    @Query("""
            SELECT p FROM MembershipPlan p
            WHERE (:active IS NULL OR p.active = :active)
            ORDER BY p.durationDays, p.name
            """)
    List<MembershipPlan> findByStatus(@Param("active") Boolean active);
}
