package com.neongym.dto;

import java.math.BigDecimal;

/** Resultado de registrar el pago de una membresía (con la matrícula, si correspondía). */
public record PaymentReceipt(Long clientId, String clientName, String planName, BigDecimal membershipAmount,
                             BigDecimal enrollmentAmount) {

    public BigDecimal total() {
        return membershipAmount.add(enrollmentAmount);
    }

    public boolean includesEnrollment() {
        return enrollmentAmount.signum() > 0;
    }
}
