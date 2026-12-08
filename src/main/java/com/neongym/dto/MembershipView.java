package com.neongym.dto;

import com.neongym.entity.MembershipStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Membresía lista para mostrar, con su estado ya calculado.
 *
 * @param daysToEnd   días desde hoy hasta la fecha de fin (negativo si ya venció)
 * @param daysToStart días desde hoy hasta la fecha de inicio (positivo si aún no inicia)
 */
public record MembershipView(Long id, Long clientId, String clientName, String clientDocument, String planName,
                             LocalDate startDate, LocalDate endDate, BigDecimal appliedPrice,
                             MembershipStatus status, long daysToEnd, long daysToStart) {

    /** Solo se pueden cancelar membresías vigentes o programadas. */
    public boolean cancellable() {
        return status == MembershipStatus.SCHEDULED || status == MembershipStatus.ACTIVE
                || status == MembershipStatus.EXPIRING_SOON;
    }

    /** Texto descriptivo del tiempo restante (p. ej. "Vence en 3 días"). */
    public String remainingText() {
        return switch (status) {
            case SCHEDULED -> daysToStart == 1 ? "Inicia mañana" : "Inicia en " + daysToStart + " días";
            case ACTIVE, EXPIRING_SOON -> daysToEnd == 0 ? "Vence hoy"
                    : daysToEnd == 1 ? "Vence mañana" : "Vence en " + daysToEnd + " días";
            case EXPIRED -> daysToEnd == -1 ? "Venció ayer" : "Venció hace " + (-daysToEnd) + " días";
            case CANCELLED -> "";
        };
    }
}
