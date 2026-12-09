package com.neongym.service;

import java.util.Locale;

/** Construye patrones LIKE seguros a partir del texto que escribe el usuario. */
final class SearchPatterns {

    /** Longitud máxima del texto de búsqueda (igual que el maxlength del campo en el navegador). */
    static final int MAX_LENGTH = 100;

    private SearchPatterns() {
    }

    /**
     * "ana_m" → "%ana\_m%". Escapa los comodines (% y _) para que se busquen literalmente.
     * Debe usarse con {@code ESCAPE '\'} en la consulta.
     */
    static String contains(String text) {
        String t = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        if (t.length() > MAX_LENGTH) {
            t = t.substring(0, MAX_LENGTH);
        }
        String escaped = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
