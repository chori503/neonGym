package com.neongym.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.PaymentMethod;
import com.neongym.repository.PaymentRepository;
import com.neongym.support.IntegrationTest;
import com.neongym.support.TestFixtures;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Registro y consulta de pagos contra PostgreSQL. */
@IntegrationTest
@Transactional
@WithMockUser(username = "admin", roles = "EMPLOYEE")
class PaymentControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PaymentRepository payments;

    @Autowired
    private TestFixtures data;

    private LocalDate today;
    private Client client;
    private Membership membership;

    @BeforeEach
    void setUp() {
        today = data.today();
        client = data.client("Lucía", "Ficticia");
        MembershipPlan monthly = data.plan("Mensual", 30, "25.00");
        membership = data.membership(client, monthly, today, today.plusDays(29));
    }

    @Test
    void registersPartialThenFullPaymentAndShowsStatus() throws Exception {
        mvc.perform(pay("10.00", today, "CASH", ""))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("successMessage", containsString("$10.00")));

        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(containsString("Pago parcial")))
                .andExpect(content().string(containsString("$10.00 de $25.00")))
                .andExpect(content().string(containsString("Historial de pagos")));

        mvc.perform(pay("15", today, "TRANSFER", "trx-5501")).andExpect(redirectedUrl("/clients/" + client.getId()));

        assertThat(payments.sumByMembership(membership.getId())).isEqualByComparingTo("25.00");
        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(containsString(">Pagada<")))
                .andExpect(content().string(containsString("TRX-5501")))
                .andExpect(content().string(not(containsString("membershipId=" + membership.getId()))));
    }

    @Test
    void rejectsOverpaymentAndFullyPaidMembership() throws Exception {
        mvc.perform(pay("25.01", today, "CASH", null))
                .andExpect(view().name("payments/form"))
                .andExpect(content().string(containsString("supera el saldo pendiente ($25.00)")));

        data.payment(membership, "25.00", today, PaymentMethod.CASH, null);
        mvc.perform(get("/payments/new").param("membershipId", membership.getId().toString()))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("pagada en su totalidad")));
        mvc.perform(pay("1.00", today, "CASH", null))
                .andExpect(content().string(containsString("pagada en su totalidad")));

        assertThat(payments.count()).isEqualTo(1);
    }

    @Test
    void rejectsInvalidAmountsAndDates() throws Exception {
        for (String amount : new String[] {"0", "-5", "10.555", "abc"}) {
            mvc.perform(pay(amount, today, "CASH", null))
                    .andExpect(view().name("payments/form"))
                    .andExpect(model().attributeHasFieldErrors("form", "amount"));
        }
        mvc.perform(pay("5", today.plusDays(1), "CASH", null))
                .andExpect(content().string(containsString("no puede ser futura")));
        mvc.perform(post("/payments").with(csrf())
                        .param("membershipId", membership.getId().toString()))
                .andExpect(model().attributeHasFieldErrors("form", "amount", "paymentDate", "method"));

        assertThat(payments.count()).isZero();
    }

    @Test
    void referenceIsRequiredForCardAndMustBeUnique() throws Exception {
        mvc.perform(pay("5", today, "CARD", ""))
                .andExpect(model().attributeHasFieldErrorCode("form", "reference", "invalid"));

        mvc.perform(pay("5", today, "CARD", "VOU-777")).andExpect(redirectedUrl("/clients/" + client.getId()));
        mvc.perform(pay("5", today, "TRANSFER", " vou-777 "))
                .andExpect(model().attributeHasFieldErrorCode("form", "reference", "duplicate"));

        assertThat(payments.count()).isEqualTo(1);
    }

    @Test
    void cancelledMembershipCannotReceivePaymentsAndPaidMembershipCannotBeCancelled() throws Exception {
        data.payment(membership, "5.00", today, PaymentMethod.CASH, null);
        mvc.perform(post("/memberships/{id}/cancel", membership.getId()).with(csrf())
                        .with(user("admin").roles("ADMIN"))
                        .header("Referer", "http://localhost/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("con pagos registrados")));
        assertThat(membership.isCancelled()).isFalse();

        Membership other = data.membership(data.client("Mario", "Demo"), membership.getPlan(),
                today.plusDays(40), today.plusDays(69));
        other.cancel();
        mvc.perform(post("/payments").with(csrf())
                        .param("membershipId", other.getId().toString())
                        .param("amount", "5").param("paymentDate", today.toString()).param("method", "CASH"))
                .andExpect(content().string(containsString("membresía cancelada")));
    }

    @Test
    void historyFiltersByClientDateRangeAndMethodWithTotal() throws Exception {
        Client other = data.client("Mario", "Demo");
        Membership otherMembership = data.membership(other, membership.getPlan(), today, today.plusDays(29));
        data.payment(membership, "10.00", today.minusDays(10), PaymentMethod.CASH, null);
        data.payment(membership, "5.00", today.minusDays(2), PaymentMethod.CARD, "V-1");
        data.payment(otherMembership, "25.00", today, PaymentMethod.TRANSFER, "T-1");

        mvc.perform(get("/payments"))
                .andExpect(content().string(containsString("$40.00")))
                .andExpect(content().string(containsString("(3 pagos)")));
        mvc.perform(get("/payments").param("q", "ficticia"))
                .andExpect(content().string(containsString("$15.00")))
                .andExpect(content().string(not(containsString("Mario Demo"))));
        mvc.perform(get("/payments").param("from", today.minusDays(3).toString()).param("to", today.toString()))
                .andExpect(content().string(containsString("$30.00")))
                .andExpect(content().string(containsString("(2 pagos)")));
        mvc.perform(get("/payments").param("method", "TRANSFER"))
                .andExpect(content().string(containsString("(1 pago)")))
                .andExpect(content().string(containsString("T-1")));
        mvc.perform(get("/payments").param("from", today.plusDays(1).toString()))
                .andExpect(content().string(containsString("No se encontraron pagos")));
    }

    @Test
    void invalidFiltersShowMessagesInsteadOfErrors() throws Exception {
        mvc.perform(get("/payments").param("from", today.toString()).param("to", today.minusDays(1).toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("no puede ser posterior a la fecha final")));
        mvc.perform(get("/payments").param("from", "2026-13-45"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ingrese fechas válidas")));
        mvc.perform(get("/payments").param("method", "BITCOIN"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Método de pago no válido")));
    }

    @Test
    void pickerListsOnlyMembershipsWithPendingBalance() throws Exception {
        Client paidClient = data.client("Pagado", "Completo");
        Membership paid = data.membership(paidClient, membership.getPlan(), today, today.plusDays(29));
        data.payment(paid, "25.00", today, PaymentMethod.CASH, null);

        mvc.perform(get("/payments/new"))
                .andExpect(view().name("payments/select-membership"))
                .andExpect(content().string(containsString("Lucía Ficticia")))
                .andExpect(content().string(not(containsString("Pagado Completo"))));
        mvc.perform(get("/payments/new").param("q", "nadie-asi"))
                .andExpect(content().string(containsString("No hay membresías con saldo pendiente")));
        mvc.perform(get("/payments/new").param("membershipId", membership.getId().toString()))
                .andExpect(view().name("payments/form"))
                .andExpect(content().string(containsString("value=\"25.00\"")));
    }

    @Test
    void adminVoidsPaymentAndBalanceIsRestored() throws Exception {
        var payment = data.payment(membership, "25.00", today, PaymentMethod.TRANSFER, "T-500");

        mvc.perform(get("/payments/{id}/void", payment.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("payments/void"))
                .andExpect(content().string(containsString("no se elimina")));

        mvc.perform(post("/payments/{id}/void", payment.getId()).with(csrf()).with(user("admin").roles("ADMIN"))
                        .param("reason", "Monto digitado incorrectamente"))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("successMessage", containsString("anulado")));

        assertThat(payment.isVoided()).isTrue();
        assertThat(payment.getVoidedBy().getUsername()).isEqualTo("admin");
        assertThat(payments.sumByMembership(membership.getId())).isEqualByComparingTo("0");

        // El saldo vuelve a estar disponible y la referencia puede reutilizarse
        mvc.perform(pay("20.00", today, "TRANSFER", "t-500")).andExpect(redirectedUrl("/clients/" + client.getId()));
        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(containsString("Pago parcial")))
                .andExpect(content().string(containsString("$20.00 de $25.00")))
                .andExpect(content().string(containsString("Monto digitado incorrectamente")));
    }

    @Test
    void voidRequiresReasonAndCannotRepeat() throws Exception {
        var payment = data.payment(membership, "10.00", today, PaymentMethod.CASH, null);

        mvc.perform(post("/payments/{id}/void", payment.getId()).with(csrf()).with(user("admin").roles("ADMIN"))
                        .param("reason", "  "))
                .andExpect(view().name("payments/void"))
                .andExpect(model().attributeHasFieldErrors("form", "reason"));
        assertThat(payment.isVoided()).isFalse();

        payment.voidPayment(data.admin(), "Anulado antes");
        mvc.perform(get("/payments/{id}/void", payment.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("ya está anulado")));
        mvc.perform(post("/payments/{id}/void", payment.getId()).with(csrf()).with(user("admin").roles("ADMIN"))
                        .param("reason", "Otra vez"))
                .andExpect(content().string(containsString("ya está anulado")));
        mvc.perform(get("/payments/{id}/void", 999_999).with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void employeeCannotVoidPayments() throws Exception {
        var payment = data.payment(membership, "10.00", today, PaymentMethod.CASH, null);

        mvc.perform(get("/payments/{id}/void", payment.getId())).andExpect(status().isForbidden());
        mvc.perform(post("/payments/{id}/void", payment.getId()).with(csrf()).param("reason", "Intento de empleado"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(not(containsString("/payments/" + payment.getId() + "/void"))));
        assertThat(payment.isVoided()).isFalse();
    }

    @Test
    void historyExcludesVoidedByDefaultAndCanShowThem() throws Exception {
        data.payment(membership, "10.00", today, PaymentMethod.CASH, null);
        data.voidedPayment(membership, "15.00", today, PaymentMethod.CARD, "V-ANULADO");

        mvc.perform(get("/payments"))
                .andExpect(content().string(containsString("Total cobrado:")))
                .andExpect(content().string(containsString("$10.00")))
                .andExpect(content().string(containsString("(1 pago)")))
                .andExpect(content().string(not(containsString("V-ANULADO"))));
        mvc.perform(get("/payments").param("state", "VOIDED"))
                .andExpect(content().string(containsString("Total anulado:")))
                .andExpect(content().string(containsString("V-ANULADO")))
                .andExpect(content().string(containsString("Registrado por error (prueba)")));
        mvc.perform(get("/payments").param("state", "ALL"))
                .andExpect(content().string(containsString("Total cobrado (sin anulados):")))
                .andExpect(content().string(containsString("(2 pagos)")))
                .andExpect(content().string(containsString("V-ANULADO")));
    }

    @Test
    void membershipWhosePaymentsWereAllVoidedCanBeCancelled() throws Exception {
        data.voidedPayment(membership, "25.00", today, PaymentMethod.CASH, null);

        mvc.perform(post("/memberships/{id}/cancel", membership.getId()).with(csrf())
                        .with(user("admin").roles("ADMIN")))
                .andExpect(redirectedUrl("/clients/" + client.getId()));
        assertThat(membership.isCancelled()).isTrue();
    }

    @Test
    void missingMembershipReturnsNotFound() throws Exception {
        mvc.perform(get("/payments/new").param("membershipId", "999999")).andExpect(status().isNotFound());
    }

    private MockHttpServletRequestBuilder pay(String amount, LocalDate date, String method, String reference) {
        MockHttpServletRequestBuilder request = post("/payments").with(csrf())
                .param("membershipId", membership.getId().toString())
                .param("amount", amount)
                .param("paymentDate", date.toString())
                .param("method", method);
        return reference == null ? request : request.param("reference", reference);
    }
}
