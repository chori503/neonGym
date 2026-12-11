package com.neongym.entity;

/** Qué se está cobrando en un pago. */
public enum PaymentConcept {
    MEMBERSHIP("Membresía"),
    ENROLLMENT("Matrícula");

    private final String label;

    PaymentConcept(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
