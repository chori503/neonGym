package com.neongym.repository;

import com.neongym.entity.Payment;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import com.neongym.entity.PaymentConcept;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment>,
        PaymentRepositoryCustom {

    @Override
    @EntityGraph(attributePaths = {"membership", "membership.client", "membership.plan", "registeredBy", "voidedBy"})
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"membership", "membership.plan", "registeredBy", "voidedBy"})
    List<Payment> findByMembershipClientIdOrderByPaymentDateDescIdDesc(Long clientId);

    /** Total pagado por la membresía (concepto membresía, sin pagos anulados; la matrícula no cuenta). */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.membership.id = :membershipId "
            + "AND p.voided = false AND p.concept = com.neongym.entity.PaymentConcept.MEMBERSHIP")
    BigDecimal sumByMembership(@Param("membershipId") Long membershipId);

    /** Total pagado por membresía, para varias a la vez: filas [membershipId, suma]. */
    @Query("""
            SELECT p.membership.id, SUM(p.amount) FROM Payment p
            WHERE p.membership.id IN :ids AND p.voided = false
              AND p.concept = com.neongym.entity.PaymentConcept.MEMBERSHIP
            GROUP BY p.membership.id
            """)
    List<Object[]> sumByMemberships(@Param("ids") Collection<Long> membershipIds);

    /** Referencia ya usada por un pago válido del mismo concepto (los anulados pueden reutilizarla). */
    boolean existsByReferenceIgnoreCaseAndConceptAndVoidedFalse(String reference, PaymentConcept concept);

    /** ¿La membresía ya tiene su pago válido? */
    boolean existsByMembershipIdAndConceptAndVoidedFalse(Long membershipId, PaymentConcept concept);

    /** ¿El cliente ya pagó la matrícula (pago válido)? */
    boolean existsByClientIdAndConceptAndVoidedFalse(Long clientId, PaymentConcept concept);

    Optional<Payment> findFirstByClientIdAndConceptAndVoidedFalse(Long clientId, PaymentConcept concept);

    List<Payment> findByMembershipIdAndConceptAndVoidedFalse(Long membershipId, PaymentConcept concept);

    /** Suma de pagos de membresías no canceladas. */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.membership.cancelled = false "
            + "AND p.voided = false AND p.concept = com.neongym.entity.PaymentConcept.MEMBERSHIP")
    BigDecimal sumOfNonCancelledMemberships();
}
