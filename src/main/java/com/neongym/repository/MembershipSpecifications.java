package com.neongym.repository;

import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipStatus;
import jakarta.persistence.criteria.Join;
import java.time.LocalDate;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filtros de membresías como consultas parametrizadas (Criteria API).
 * {@link #hasStatus} reproduce en SQL las reglas de {@code MembershipStatusCalculator}.
 */
public final class MembershipSpecifications {

    private MembershipSpecifications() {
    }

    /**
     * @param today        fecha actual
     * @param soonLimit    hoy + días de anticipación (último día considerado "próxima a vencer")
     */
    public static Specification<Membership> hasStatus(MembershipStatus status, LocalDate today, LocalDate soonLimit) {
        return (root, query, cb) -> switch (status) {
            case CANCELLED -> cb.isTrue(root.get("cancelled"));
            case EXPIRED -> cb.and(cb.isFalse(root.get("cancelled")),
                    cb.lessThan(root.get("endDate"), today));
            case SCHEDULED -> cb.and(cb.isFalse(root.get("cancelled")),
                    cb.greaterThan(root.get("startDate"), today));
            case EXPIRING_SOON -> cb.and(cb.isFalse(root.get("cancelled")),
                    cb.lessThanOrEqualTo(root.get("startDate"), today),
                    cb.between(root.get("endDate"), today, soonLimit));
            case ACTIVE -> cb.and(cb.isFalse(root.get("cancelled")),
                    cb.lessThanOrEqualTo(root.get("startDate"), today),
                    cb.greaterThan(root.get("endDate"), soonLimit));
        };
    }

    /** Coincidencia por nombre, apellido o documento del cliente (patrón LIKE ya escapado, en minúsculas). */
    public static Specification<Membership> clientMatches(String pattern) {
        return (root, query, cb) -> {
            Join<Membership, Client> client = root.join("client");
            char escape = '\\';
            return cb.or(
                    cb.like(cb.lower(client.get("firstName")), pattern, escape),
                    cb.like(cb.lower(client.get("lastName")), pattern, escape),
                    cb.like(cb.lower(cb.concat(cb.concat(client.get("firstName"), " "), client.get("lastName"))),
                            pattern, escape),
                    cb.like(cb.lower(client.get("documentNumber")), pattern, escape));
        };
    }
}
