package com.neongym.validation;

import com.neongym.entity.DocumentType;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reglas del documento de identidad según su tipo.
 * <ul>
 *   <li>DUI: 8 dígitos, guion y dígito verificador ({@code 12345678-4}). Se verifica el dígito.</li>
 *   <li>Pasaporte y carné de residente: 6 a 20 letras o números, sin símbolos (se guardan en mayúsculas).</li>
 * </ul>
 */
public final class DocumentNumbers {

    private static final Pattern DUI = Pattern.compile(ValidationPatterns.DUI);
    private static final Pattern FOREIGN = Pattern.compile(ValidationPatterns.FOREIGN_DOCUMENT);

    private DocumentNumbers() {
    }

    /** DUI: agrega el guion si falta. Otros: mayúsculas. En ambos casos sin espacios alrededor. */
    public static String normalize(DocumentType type, String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim().toUpperCase(Locale.ROOT);
        if (type == DocumentType.DUI && v.matches("^\\d{9}$")) {
            v = v.substring(0, 8) + "-" + v.substring(8);
        }
        return v;
    }

    public static boolean isValid(DocumentType type, String value) {
        if (type == null || value == null || value.isBlank()) {
            return false;
        }
        String v = value.trim();
        return switch (type) {
            case DUI -> DUI.matcher(v).matches() && isValidDui(normalize(type, v));
            case PASSPORT, RESIDENT_CARD -> FOREIGN.matcher(v).matches();
        };
    }

    /** Algoritmo del DUI: pesos 9..2 sobre los 8 primeros dígitos; verificador = (10 - suma mod 10) mod 10. */
    static boolean isValidDui(String dui) {
        String digits = dui.replace("-", "");
        int sum = 0;
        for (int i = 0; i < 8; i++) {
            sum += Character.digit(digits.charAt(i), 10) * (9 - i);
        }
        int expected = (10 - sum % 10) % 10;
        return Character.digit(digits.charAt(8), 10) == expected;
    }

    /** Mensaje de error específico para el tipo seleccionado. */
    public static String errorMessage(DocumentType type, String value) {
        if (type == DocumentType.DUI) {
            String v = value == null ? "" : value.trim();
            return DUI.matcher(v).matches()
                    ? "El dígito verificador del DUI no es correcto"
                    : "El DUI debe tener 8 dígitos, guion y dígito verificador (ej.: 12345678-9)";
        }
        return "El " + type.getLabel().toLowerCase(Locale.ROOT) + " debe tener de 6 a 20 letras o números, sin símbolos";
    }
}
