package com.neongym.entity;

/** Métodos de pago aceptados. */
public enum PaymentMethod {
    CASH("Efectivo", false),
    CARD("Tarjeta", true),
    TRANSFER("Transferencia", true);

    private final String label;
    private final boolean referenceRequired;

    PaymentMethod(String label, boolean referenceRequired) {
        this.label = label;
        this.referenceRequired = referenceRequired;
    }

    public String getLabel() {
        return label;
    }

    /** Tarjeta y transferencia requieren el número de voucher/autorización o de transacción. */
    public boolean isReferenceRequired() {
        return referenceRequired;
    }
}
