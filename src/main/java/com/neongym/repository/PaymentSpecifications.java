package com.neongym.repository;

import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.Payment;
import com.neongym.entity.PaymentConcept;
import com.neongym.entity.PaymentMethod;
import jakarta.persistence.criteria.Join;
import java.time.LocalDate;
import org.springframework.data.jpa.domain.Specification;

/** Filtros del historial de pagos (consultas parametrizadas con Criteria API). */
public final class PaymentSpecifications {

    private PaymentSpecifications() {
    }

    /** Nombre, apellido, nombre completo o documento del cliente (patrón LIKE escapado, en minúsculas). */
    public static Specification<Payment> clientMatches(String pattern) {
        return (root, query, cb) -> {
            Join<Payment, Membership> membership = root.join("membership");
            Join<Membership, Client> client = membership.join("client");
            char escape = '\\';
            return cb.or(
                    cb.like(cb.lower(client.get("firstName")), pattern, escape),
                    cb.like(cb.lower(client.get("lastName")), pattern, escape),
                    cb.like(cb.lower(cb.concat(cb.concat(client.get("firstName"), " "), client.get("lastName"))),
                            pattern, escape),
                    cb.like(cb.lower(client.get("documentNumber")), pattern, escape));
        };
    }

    public static Specification<Payment> paidOnOrAfter(LocalDate from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("paymentDate"), from);
    }

    public static Specification<Payment> paidOnOrBefore(LocalDate to) {
        return (root, query, cb) -> cb.lessThanOrEqualTo(root.get("paymentDate"), to);
    }

    public static Specification<Payment> isVoided(boolean voided) {
        return (root, query, cb) -> cb.equal(root.get("voided"), voided);
    }

    public static Specification<Payment> hasConcept(PaymentConcept concept) {
        return (root, query, cb) -> cb.equal(root.get("concept"), concept);
    }

    public static Specification<Payment> hasMethod(PaymentMethod method) {
        return (root, query, cb) -> cb.equal(root.get("method"), method);
    }
}
