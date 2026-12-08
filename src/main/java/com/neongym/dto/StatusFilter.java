package com.neongym.dto;

import java.util.Locale;

/** Filtro de estado activo/inactivo usado en los listados. */
public enum StatusFilter {
    ALL(null),
    ACTIVE(Boolean.TRUE),
    INACTIVE(Boolean.FALSE);

    private final Boolean active;

    StatusFilter(Boolean active) {
        this.active = active;
    }

    /** {@code null} significa "todos". */
    public Boolean active() {
        return active;
    }

    /** Valor del parámetro en la URL (all, active, inactive). */
    public String param() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Interpreta el parámetro de la URL; cualquier valor desconocido equivale a "todos". */
    public static StatusFilter fromParam(String value) {
        if (value != null) {
            for (StatusFilter f : values()) {
                if (f.param().equalsIgnoreCase(value.trim())) {
                    return f;
                }
            }
        }
        return ALL;
    }
}
