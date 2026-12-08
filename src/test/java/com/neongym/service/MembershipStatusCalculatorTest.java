package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.neongym.config.AppProperties;
import com.neongym.entity.MembershipStatus;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Cálculo de vencimientos y estados con una fecha fija: hoy = 10/03/2026, aviso = 5 días. */
class MembershipStatusCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    private final MembershipStatusCalculator calculator = new MembershipStatusCalculator(
            Clock.fixed(TODAY.atTime(12, 0).toInstant(ZoneOffset.ofHours(-6)), ZoneId.of("America/El_Salvador")),
            new AppProperties("America/El_Salvador", 5, 30, 90));

    @ParameterizedTest(name = "inicio {0}, fin {1} → {2}")
    @CsvSource({
            // Vencida: terminó ayer
            "2026-02-08, 2026-03-09, EXPIRED",
            // Vence hoy: todavía vigente y próxima a vencer
            "2026-02-09, 2026-03-10, EXPIRING_SOON",
            // Límite: vence en exactamente 5 días → próxima a vencer
            "2026-02-14, 2026-03-15, EXPIRING_SOON",
            // Límite: vence en 6 días → activa
            "2026-02-15, 2026-03-16, ACTIVE",
            // Inicia hoy y dura 30 días → activa
            "2026-03-10, 2026-04-08, ACTIVE",
            // Plan de un solo día que es hoy
            "2026-03-10, 2026-03-10, EXPIRING_SOON",
            // Inicia mañana → programada (aunque venza pronto)
            "2026-03-11, 2026-03-13, SCHEDULED",
            "2026-04-01, 2026-04-30, SCHEDULED"
    })
    void computesStatusFromDates(LocalDate start, LocalDate end, MembershipStatus expected) {
        assertThat(calculator.statusOf(start, end, false)).isEqualTo(expected);
    }

    @Test
    void cancelledTakesPrecedenceOverDates() {
        assertThat(calculator.statusOf(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 30), true))
                .isEqualTo(MembershipStatus.CANCELLED);
    }

    @Test
    void usesFixedTodayAndExpiringLimit() {
        assertThat(calculator.today()).isEqualTo(TODAY);
        assertThat(calculator.expiringSoonLimit(TODAY)).isEqualTo(LocalDate.of(2026, 3, 15));
    }

    @ParameterizedTest(name = "inicio {0} + {1} días → vence {2}")
    @CsvSource({
            "2026-01-01, 30, 2026-01-30",
            "2026-01-31, 30, 2026-03-01",   // cruza febrero (28 días en 2026)
            "2028-02-01, 30, 2028-03-01",   // año bisiesto (29 días en febrero)
            "2026-12-15, 30, 2027-01-13",   // cambio de año
            "2026-03-10, 1, 2026-03-10",    // plan de un día
            "2026-01-01, 365, 2026-12-31"
    })
    void endDateIsInclusive(LocalDate start, int days, LocalDate expectedEnd) {
        assertThat(MembershipStatusCalculator.endDateFor(start, days)).isEqualTo(expectedEnd);
    }

    @Test
    void rejectsNonPositiveDuration() {
        assertThatThrownBy(() -> MembershipStatusCalculator.endDateFor(TODAY, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
