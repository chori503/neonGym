package com.neongym.entity;

import java.math.BigDecimal;

/** Situación de pago de una membresía, calculada a partir de los pagos registrados. */
public enum PaymentStatus {
    PAID("Pagada", "text-bg-success"),
    PARTIAL("Pago parcial", "text-bg-warning"),
    PENDING("Pendiente de pago", "text-bg-danger");

    private final String label;
    private final String badgeClass;

    PaymentStatus(String label, String badgeClass) {
        this.label = label;
        this.badgeClass = badgeClass;
    }

    public String getLabel() {
        return label;
    }

    public String getBadgeClass() {
        return badgeClass;
    }

    public static PaymentStatus of(BigDecimal price, BigDecimal paid) {
        if (paid.compareTo(price) >= 0) {
            return PAID;
        }
        return paid.signum() > 0 ? PARTIAL : PENDING;
    }
}
