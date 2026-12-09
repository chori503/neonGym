package com.neongym.validation;

/** Teléfonos de El Salvador: se guardan con el formato ####-####. */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /** "71234567" o "7123-4567" → "7123-4567". Un valor vacío se convierte en null. */
    public static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String digits = value.replaceAll("\\D", "");
        if (digits.length() != 8) {
            return value.trim();
        }
        return digits.substring(0, 4) + "-" + digits.substring(4);
    }
}
