package com.neongym.exception;

/** Intento de registrar un dato que debe ser único (p. ej. documento o nombre de usuario). */
public class DuplicateResourceException extends BusinessException {

    private final String field;

    public DuplicateResourceException(String field, String message) {
        super(message);
        this.field = field;
    }

    /** Campo del formulario al que corresponde el error. */
    public String getField() {
        return field;
    }
}
