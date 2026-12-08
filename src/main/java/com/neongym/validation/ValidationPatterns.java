package com.neongym.validation;

/** Expresiones regulares compartidas por los DTOs (y replicadas en los atributos pattern del HTML). */
public final class ValidationPatterns {

    /** 3-50 caracteres: minúsculas, dígitos, punto, guion y guion bajo (igual que la restricción de BD). */
    public static final String USERNAME = "^[a-zA-Z0-9._-]{3,50}$";

    /** Mínimo 8 caracteres con al menos una letra y un dígito. */
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";

    /** Nombres y apellidos: letras (con tildes), espacios, apóstrofo, punto y guion. */
    public static final String PERSON_NAME = "^[\\p{L}][\\p{L} '.-]*$";

    /** Teléfono opcional: 8 a 20 caracteres con dígitos, espacios, guiones y "+" inicial. */
    public static final String PHONE = "^\\+?[0-9][0-9 -]{6,18}[0-9]$";

    /** Correo con dominio y extensión (igual que la restricción CHECK de la base de datos). */
    public static final String EMAIL = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$";

    private ValidationPatterns() {
    }
}
