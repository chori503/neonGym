package com.neongym.repository;

import com.neongym.entity.Membership;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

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

    /**
     * Bloquea la fila (SELECT ... FOR UPDATE) mientras se registra un pago, para que dos pagos
     * simultáneos de la misma membresía no superen juntos el precio aplicado.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Membership m WHERE m.id = :id")
    Optional<Membership> findByIdForUpdate(@Param("id") Long id);

    /** Membresías no canceladas, con costo y sin pago registrado, filtradas por cliente (para cobrarlas). */
    @Query(value = """
            SELECT m FROM Membership m JOIN FETCH m.client c JOIN FETCH m.plan
            WHERE m.cancelled = false
              AND m.appliedPrice > 0
              AND NOT EXISTS (SELECT 1 FROM Payment p WHERE p.membership = m AND p.voided = false AND p.concept = com.neongym.entity.PaymentConcept.MEMBERSHIP)
              AND (LOWER(c.firstName) LIKE :pattern ESCAPE '\\'
                OR LOWER(c.lastName) LIKE :pattern ESCAPE '\\'
                OR LOWER(CONCAT(c.firstName, ' ', c.lastName)) LIKE :pattern ESCAPE '\\'
                OR LOWER(c.documentNumber) LIKE :pattern ESCAPE '\\')
            """,
            countQuery = """
            SELECT COUNT(m) FROM Membership m JOIN m.client c
            WHERE m.cancelled = false
              AND m.appliedPrice > 0
              AND NOT EXISTS (SELECT 1 FROM Payment p WHERE p.membership = m AND p.voided = false AND p.concept = com.neongym.entity.PaymentConcept.MEMBERSHIP)
              AND (LOWER(c.firstName) LIKE :pattern ESCAPE '\\'
                OR LOWER(c.lastName) LIKE :pattern ESCAPE '\\'
                OR LOWER(CONCAT(c.firstName, ' ', c.lastName)) LIKE :pattern ESCAPE '\\'
                OR LOWER(c.documentNumber) LIKE :pattern ESCAPE '\\')
            """)
    Page<Membership> findWithPendingBalance(@Param("pattern") String pattern, Pageable pageable);

    /** Suma de precios aplicados de las membresías no canceladas (lo que se debe cobrar en total). */
    @Query("SELECT COALESCE(SUM(m.appliedPrice), 0) FROM Membership m WHERE m.cancelled = false")
    BigDecimal sumAppliedPriceOfNonCancelled();
}
