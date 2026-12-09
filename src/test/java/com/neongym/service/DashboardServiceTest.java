package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.dto.DashboardSummary;
import com.neongym.dto.MembershipView;
import com.neongym.dto.PaymentView;
import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.PaymentMethod;
import com.neongym.support.IntegrationTest;
import com.neongym.support.TestFixtures;
import java.time.LocalDate;
import java.util.Comparator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/** Los indicadores del dashboard se calculan con datos reales de PostgreSQL (no valores estáticos). */
@IntegrationTest
@Transactional
class DashboardServiceTest {

    @Autowired
    private DashboardService dashboard;

    @Autowired
    private TestFixtures data;

    @Test
    void emptyDatabaseShowsZeros() {
        DashboardSummary s = dashboard.summary();

        assertThat(s.totalClients()).isZero();
        assertThat(s.activeMemberships()).isZero();
        assertThat(s.expiringSoonMemberships()).isZero();
        assertThat(s.expiredMemberships()).isZero();
        assertThat(s.totalIncome()).isEqualByComparingTo("0");
        assertThat(s.pendingBalance()).isEqualByComparingTo("0");
        assertThat(s.expiringSoon()).isEmpty();
        assertThat(s.recentPayments()).isEmpty();
    }

    @Test
    void computesEveryIndicatorFromTheDatabase() {
        LocalDate today = data.today();
        MembershipPlan monthly = data.plan("Mensual", 30, "25.00");

        Client ana = data.client("Ana", "Activa");
        Client beto = data.client("Beto", "Pronto");
        Client carla = data.client("Carla", "Vencida");
        Client dani = data.client("Dani", "Futura");
        data.inactiveClient("Eva", "Inactiva");

        Membership active = data.membership(ana, monthly, today.minusDays(5), today.plusDays(24));
        Membership expiring = data.membership(beto, monthly, today.minusDays(27), today.plusDays(2));
        Membership expired = data.membership(carla, monthly, today.minusDays(60), today.minusDays(31));
        data.membership(dani, monthly, today.plusDays(3), today.plusDays(32));
        Membership cancelled = data.membership(dani, monthly, today.minusDays(40), today.minusDays(35));
        cancelled.cancel();

        LocalDate lastMonth = today.withDayOfMonth(1).minusDays(1);
        data.payment(expired, "25.00", lastMonth, PaymentMethod.CASH, null);
        data.payment(active, "25.00", today, PaymentMethod.CARD, "V-100");
        data.payment(expiring, "10.00", today, PaymentMethod.CASH, null);
        // Un pago anulado no cuenta como ingreso ni reduce el saldo, ni aparece en "últimos pagos"
        data.voidedPayment(expiring, "15.00", today, PaymentMethod.CARD, "V-NULO");

        DashboardSummary s = dashboard.summary();

        assertThat(s.totalClients()).isEqualTo(5);
        assertThat(s.activeClients()).isEqualTo(4);
        assertThat(s.activeMemberships()).isEqualTo(1);
        assertThat(s.expiringSoonMemberships()).isEqualTo(1);
        assertThat(s.expiredMemberships()).isEqualTo(1);
        assertThat(s.scheduledMemberships()).isEqualTo(1);
        assertThat(s.totalIncome()).isEqualByComparingTo("60.00");
        assertThat(s.monthIncome()).isEqualByComparingTo("35.00");
        // 4 membresías no canceladas × $25 = $100, menos $60 pagados
        assertThat(s.pendingBalance()).isEqualByComparingTo("40.00");
        assertThat(s.expiringSoon()).extracting("clientName").containsExactly("Beto Pronto");
        assertThat(s.recentPayments()).hasSize(3);
        assertThat(s.recentPayments().getFirst().paymentDate()).isEqualTo(today);
        assertThat(s.recentPayments().getLast().paymentDate()).isEqualTo(lastMonth);
    }

    @Test
    void listsAreLimitedToFiveAndOrdered() {
        LocalDate today = data.today();
        MembershipPlan monthly = data.plan("Mensual", 30, "25.00");
        for (int i = 0; i < 7; i++) {
            int daysLeft = i % 6;
            Membership m = data.membership(data.client("Socio" + i, "Prueba"), monthly,
                    today.plusDays(daysLeft).minusDays(29), today.plusDays(daysLeft));
            data.payment(m, "1.00", today.minusDays(i), PaymentMethod.CASH, null);
        }

        DashboardSummary s = dashboard.summary();

        assertThat(s.expiringSoonMemberships()).isEqualTo(7);
        assertThat(s.expiringSoon()).hasSize(5)
                .extracting(MembershipView::daysToEnd).isSorted();
        assertThat(s.recentPayments()).hasSize(5)
                .extracting(PaymentView::paymentDate).isSortedAccordingTo(Comparator.reverseOrder());
    }
}
