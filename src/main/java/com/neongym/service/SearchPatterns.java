package com.neongym.service;

import java.util.Locale;

/** Construye patrones LIKE seguros a partir del texto que escribe el usuario. */
final class SearchPatterns {

    private SearchPatterns() {
    }

    /**
     * "ana_m" → "%ana\_m%". Escapa los comodines (% y _) para que se busquen literalmente.
     * Debe usarse con {@code ESCAPE '\'} en la consulta.
     */
    static String contains(String text) {
        String t = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        String escaped = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
