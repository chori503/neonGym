package com.neongym.validation;

/** Expresiones regulares compartidas por los DTOs (y replicadas en los atributos pattern del HTML). */
public final class ValidationPatterns {

    /** 3-50 caracteres: minúsculas, dígitos, punto, guion y guion bajo (igual que la restricción de BD). */
    public static final String USERNAME = "^[a-zA-Z0-9._-]{3,50}$";

    /** Mínimo 8 caracteres con al menos una letra y un dígito. */
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";

    private ValidationPatterns() {
    }
}
