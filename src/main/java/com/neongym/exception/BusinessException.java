package com.neongym.exception;

/** Violación de una regla de negocio. El mensaje se muestra tal cual al usuario. */
public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
