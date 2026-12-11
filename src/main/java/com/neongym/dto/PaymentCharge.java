package com.neongym.dto;

import java.math.BigDecimal;

/**
 * Lo que se cobra al pagar una membresía: su precio completo y, si es el primer pago del cliente,
 * la matrícula.
 */
public record PaymentCharge(BigDecimal membershipAmount, BigDecimal enrollmentAmount) {

    public boolean includesEnrollment() {
        return enrollmentAmount.signum() > 0;
    }

    public BigDecimal total() {
        return membershipAmount.add(enrollmentAmount);
    }
}
