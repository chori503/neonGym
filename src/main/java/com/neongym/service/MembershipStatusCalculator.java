package com.neongym.service;

import com.neongym.config.AppProperties;
import com.neongym.entity.MembershipStatus;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * Reglas de vigencia de las membresías (fechas inclusivas):
 * <ul>
 *   <li>CANCELLED: anulada manualmente.</li>
 *   <li>EXPIRED: la fecha de fin es anterior a hoy.</li>
 *   <li>SCHEDULED: la fecha de inicio es posterior a hoy.</li>
 *   <li>EXPIRING_SOON: vigente y vence entre hoy y hoy + N días (N = app.expiring-soon-days, 5).</li>
 *   <li>ACTIVE: vigente y vence después de hoy + N días.</li>
 * </ul>
 * Las consultas de filtrado ({@code MembershipSpecifications}) aplican exactamente las mismas condiciones.
 */
@Component
public class MembershipStatusCalculator {

    private final Clock clock;
    private final int expiringSoonDays;

    public MembershipStatusCalculator(Clock clock, AppProperties properties) {
        this.clock = clock;
        this.expiringSoonDays = properties.expiringSoonDays();
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Última fecha de vencimiento que todavía se considera "próxima a vencer". */
    public LocalDate expiringSoonLimit(LocalDate today) {
        return today.plusDays(expiringSoonDays);
    }

    public MembershipStatus statusOf(LocalDate start, LocalDate end, boolean cancelled) {
        return statusOf(start, end, cancelled, today());
    }

    public MembershipStatus statusOf(LocalDate start, LocalDate end, boolean cancelled, LocalDate today) {
        if (cancelled) {
            return MembershipStatus.CANCELLED;
        }
        if (end.isBefore(today)) {
            return MembershipStatus.EXPIRED;
        }
        if (start.isAfter(today)) {
            return MembershipStatus.SCHEDULED;
        }
        if (!end.isAfter(expiringSoonLimit(today))) {
            return MembershipStatus.EXPIRING_SOON;
        }
        return MembershipStatus.ACTIVE;
    }

    /** Fecha de fin inclusiva: un plan de 30 días que inicia el día 1 vence el día 30. */
    public static LocalDate endDateFor(LocalDate start, int durationDays) {
        if (durationDays < 1) {
            throw new IllegalArgumentException("La duración debe ser de al menos 1 día");
        }
        return start.plusDays(durationDays - 1L);
    }
}
