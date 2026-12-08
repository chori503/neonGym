package com.neongym.exception;

/** Regla de negocio violada que corresponde a un campo concreto del formulario. */
public class InvalidFieldException extends BusinessException {

    private final String field;

    public InvalidFieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    /** Campo del formulario al que corresponde el error. */
    public String getField() {
        return field;
    }

    /** Código de error para BindingResult. */
    public String getErrorCode() {
        return "invalid";
    }
}
