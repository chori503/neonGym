package com.neongym.exception;

/** Intento de registrar un dato que debe ser único (p. ej. documento o nombre de usuario). */
public class DuplicateResourceException extends InvalidFieldException {

    public DuplicateResourceException(String field, String message) {
        super(field, message);
    }

    @Override
    public String getErrorCode() {
        return "duplicate";
    }
}
