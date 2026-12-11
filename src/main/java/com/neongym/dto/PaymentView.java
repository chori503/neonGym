package com.neongym.dto;

import com.neongym.entity.Payment;
import com.neongym.entity.PaymentConcept;
import com.neongym.entity.PaymentMethod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** Pago listo para mostrar, con los datos de su membresía y cliente (y de su anulación, si la hubo). */
public record PaymentView(Long id, Long membershipId, Long clientId, String clientName, String clientDocument,
                          String planName, LocalDate membershipStart, LocalDate membershipEnd, BigDecimal amount,
                          LocalDate paymentDate, PaymentMethod method, String reference, String notes,
                          String registeredBy, boolean voided, OffsetDateTime voidedAt, String voidedBy,
                          String voidReason, PaymentConcept concept) {

    public static PaymentView from(Payment p) {
        var m = p.getMembership();
        var c = m.getClient();
        return new PaymentView(p.getId(), m.getId(), c.getId(), c.getFullName(), c.getDocumentNumber(),
                m.getPlan().getName(), m.getStartDate(), m.getEndDate(), p.getAmount(), p.getPaymentDate(),
                p.getMethod(), p.getReference(), p.getNotes(), p.getRegisteredBy().getUsername(),
                p.isVoided(), p.getVoidedAt(), p.isVoided() ? p.getVoidedBy().getUsername() : null,
                p.getVoidReason(), p.getConcept());
    }
}
