package com.neongym.validation;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reglas para el documento de identidad del cliente.
 * <ul>
 *   <li>DUI salvadoreño: 8 dígitos, guion y dígito verificador ({@code 12345678-4}). Se verifica el dígito.</li>
 *   <li>Otros documentos (pasaporte, carné de residente): 5 a 20 letras, números o guiones.</li>
 * </ul>
 */
public final class DocumentNumbers {

    private static final Pattern DUI_LIKE = Pattern.compile("^\\d{8}-?\\d$");
    private static final Pattern OTHER = Pattern.compile("^[A-Z0-9][A-Z0-9-]{3,18}[A-Z0-9]$");

    private DocumentNumbers() {
    }

    /** Mayúsculas, sin espacios y, si es un DUI sin guion, con el guion agregado. */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim().replace(" ", "").toUpperCase(Locale.ROOT);
        if (v.matches("^\\d{9}$")) {
            v = v.substring(0, 8) + "-" + v.substring(8);
        }
        return v;
    }

    public static boolean isValid(String value) {
        String v = normalize(value);
        if (v == null || v.isEmpty()) {
            return false;
        }
        if (DUI_LIKE.matcher(v).matches()) {
            return isValidDui(v);
        }
        return OTHER.matcher(v).matches();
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
}
