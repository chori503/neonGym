package com.neongym.repository;

import com.neongym.entity.Payment;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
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
    @EntityGraph(attributePaths = {"membership", "membership.client", "membership.plan", "registeredBy"})
    Page<Payment> findAll(Specification<Payment> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"membership", "membership.plan", "registeredBy"})
    List<Payment> findByMembershipClientIdOrderByPaymentDateDescIdDesc(Long clientId);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.membership.id = :membershipId")
    BigDecimal sumByMembership(@Param("membershipId") Long membershipId);

    /** Total pagado por membresía, para varias a la vez: filas [membershipId, suma]. */
    @Query("""
            SELECT p.membership.id, SUM(p.amount) FROM Payment p
            WHERE p.membership.id IN :ids
            GROUP BY p.membership.id
            """)
    List<Object[]> sumByMemberships(@Param("ids") Collection<Long> membershipIds);

    boolean existsByMembershipId(Long membershipId);

    boolean existsByReferenceIgnoreCase(String reference);

    /** Suma de pagos de membresías no canceladas. */
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.membership.cancelled = false")
    BigDecimal sumOfNonCancelledMemberships();
}
