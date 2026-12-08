package com.neongym.exception;

/** El registro solicitado no existe. Se traduce a una página 404. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
