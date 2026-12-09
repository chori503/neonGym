package com.neongym.entity;

/** Tipo de documento de identidad del cliente. Cada tipo tiene su propio formato. */
public enum DocumentType {
    DUI("DUI", "12345678-9"),
    PASSPORT("Pasaporte", "A1234567"),
    RESIDENT_CARD("Carné de residente", "R123456");

    private final String label;
    private final String example;

    DocumentType(String label, String example) {
        this.label = label;
        this.example = example;
    }

    public String getLabel() {
        return label;
    }

    /** Ejemplo de formato para mostrar en el formulario. */
    public String getExample() {
        return example;
    }
}
