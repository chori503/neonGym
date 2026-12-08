package com.neongym.repository;

import com.neongym.entity.Membership;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface MembershipRepository extends JpaRepository<Membership, Long>, JpaSpecificationExecutor<Membership> {

    /** Listado paginado con cliente y plan cargados en la misma consulta (evita N+1). */
    @Override
    @EntityGraph(attributePaths = {"client", "plan"})
    Page<Membership> findAll(Specification<Membership> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"plan"})
    List<Membership> findByClientIdOrderByStartDateDesc(Long clientId);

    /** Primera membresía vigente (no cancelada) del cliente cuyo periodo se cruza con [start, end]. */
    Optional<Membership> findFirstByClientIdAndCancelledFalseAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            Long clientId, LocalDate end, LocalDate start);

    /** Última membresía no cancelada del cliente (para sugerir la fecha de renovación). */
    Optional<Membership> findFirstByClientIdAndCancelledFalseOrderByEndDateDesc(Long clientId);
}
