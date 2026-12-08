package com.neongym.entity;

/** Roles del personal que usa el sistema. */
public enum Role {
    ADMIN("Administrador"),
    EMPLOYEE("Empleado");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
