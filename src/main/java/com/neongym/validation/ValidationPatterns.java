package com.neongym.validation;

/**
 * Expresiones regulares compartidas por los DTOs. Las mismas reglas se aplican en el navegador
 * (atributos pattern y filtros de app.js) y en PostgreSQL (restricciones CHECK) cuando corresponde.
 */
public final class ValidationPatterns {

    /** 3-50 caracteres: letras sin tilde, dígitos, punto, guion y guion bajo (igual que la restricción de BD). */
    public static final String USERNAME = "^[a-zA-Z0-9._-]{3,50}$";

    /** Mínimo 8 caracteres con al menos una letra y un dígito. */
    public static final String PASSWORD = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$";

    /**
     * Nombre de persona: al menos 2 caracteres; solo letras (incluidas tildes y ñ), espacios simples,
     * apóstrofo, punto y guion; empieza y termina con letra (o punto, p. ej. "Ma."). Sin números,
     * tabuladores ni espacios dobles (solo el espacio normal seguido de una letra).
     * Ejemplos válidos: "Ana", "María José", "O'Connor", "Pérez-Gómez".
     */
    public static final String PERSON_NAME = "^\\p{L}(?:[\\p{L}'.-]| (?=\\p{L}))*[\\p{L}.]$";

    /** Teléfono de El Salvador: 8 dígitos que inician con 2 (fijo), 6 o 7 (celular); guion opcional. */
    public static final String PHONE = "^[267]\\d{3}-?\\d{4}$";

    /** Correo con usuario, dominio y extensión de al menos 2 letras, sin espacios. */
    public static final String EMAIL = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*\\.[A-Za-z]{2,}$";

    /** DUI: 8 dígitos, guion opcional y dígito verificador. */
    public static final String DUI = "^\\d{8}-?\\d$";

    /** Pasaporte o carné de residente: 6 a 20 letras o números, sin símbolos. */
    public static final String FOREIGN_DOCUMENT = "^[A-Za-z0-9]{6,20}$";

    /** Nombre de plan: letras, números, espacios y . , ' ( ) / + - ; empieza con letra o número. */
    public static final String PLAN_NAME = "^[\\p{L}\\p{N}][\\p{L}\\p{N} .,'()/+-]*$";

    /** Referencia de pago: letras, números, espacio, punto, barra y guion; empieza y termina con letra o número. */
    public static final String REFERENCE = "^[A-Za-z0-9](?:[A-Za-z0-9 ./-]*[A-Za-z0-9])?$";

    /**
     * Texto libre (dirección, descripción, notas, motivos): cualquier carácter imprimible excepto
     * los signos &lt; y &gt;, y sin caracteres de control (se permiten saltos de línea).
     */
    public static final String FREE_TEXT = "^[^<>\\p{Cntrl}]*(?:[\\r\\n]+[^<>\\p{Cntrl}]*)*$";

    private ValidationPatterns() {
    }
}
