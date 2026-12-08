package com.neongym.entity;

import java.util.Locale;

/** Estado de una membresía. Se calcula a partir de las fechas (excepto CANCELLED, que se almacena). */
public enum MembershipStatus {
    SCHEDULED("Programada", "text-bg-info"),
    ACTIVE("Activa", "text-bg-success"),
    EXPIRING_SOON("Próxima a vencer", "text-bg-warning"),
    EXPIRED("Vencida", "text-bg-danger"),
    CANCELLED("Cancelada", "text-bg-secondary");

    private final String label;
    private final String badgeClass;

    MembershipStatus(String label, String badgeClass) {
        this.label = label;
        this.badgeClass = badgeClass;
    }

    public String getLabel() {
        return label;
    }

    /** Clase de Bootstrap para el distintivo de color del estado. */
    public String getBadgeClass() {
        return badgeClass;
    }

    /** Valor usado en la URL de los filtros (p. ej. expiring_soon). */
    public String param() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Interpreta el parámetro de filtro; null significa "todos" (o un valor desconocido). */
    public static MembershipStatus fromParam(String value) {
        if (value != null) {
            for (MembershipStatus s : values()) {
                if (s.param().equalsIgnoreCase(value.trim())) {
                    return s;
                }
            }
        }
        return null;
    }
}
