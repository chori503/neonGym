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
import com.neongym.entity.Payment;
import com.neongym.entity.PaymentConcept;
import com.neongym.entity.PaymentMethod;
import com.neongym.repository.PaymentRepository;
import com.neongym.support.IntegrationTest;
import com.neongym.support.TestFixtures;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cobro de membresías contra PostgreSQL: un solo pago por membresía por su precio completo ($25.00)
 * y la matrícula ($3.00, configuración inicial de V9) una vez por cliente con su primer pago.
 */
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
    private MembershipPlan monthly;
    private Membership membership;

    @BeforeEach
    void setUp() {
        today = data.today();
        client = data.client("Lucía", "Ficticia");
        monthly = data.plan("Mensual Prueba", 30, "25.00");
        membership = data.membership(client, monthly, today, today.plusDays(29));
    }

    @Test
    void firstPaymentChargesFullPriceAndEnrollment() throws Exception {
        mvc.perform(get("/payments/new").param("membershipId", membership.getId().toString()))
                .andExpect(view().name("payments/form"))
                .andExpect(content().string(containsString("Matrícula")))
                .andExpect(content().string(containsString("$28.00")));

        mvc.perform(pay(membership, today, "CASH", null))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("successMessage", containsString("$28.00")))
                .andExpect(flash().attribute("successMessage", containsString("matrícula $3.00")));

        List<Payment> saved = clientPayments();
        assertThat(saved).extracting(Payment::getConcept)
                .containsExactlyInAnyOrder(PaymentConcept.MEMBERSHIP, PaymentConcept.ENROLLMENT);
        assertThat(saved).filteredOn(p -> p.getConcept() == PaymentConcept.MEMBERSHIP)
                .singleElement().extracting(Payment::getAmount).satisfies(a -> assertThat(a).isEqualByComparingTo("25.00"));

        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(containsString(">Pagada<")))
                .andExpect(content().string(containsString("$3.00 el")));
    }

    @Test
    void laterMembershipsChargeOnlyTheirPrice() throws Exception {
        data.enrollment(membership, "3.00", today);
        Membership next = data.membership(client, monthly, today.plusDays(30), today.plusDays(59));

        mvc.perform(get("/payments/new").param("membershipId", next.getId().toString()))
                .andExpect(content().string(not(containsString("Matrícula <span"))))
                .andExpect(content().string(containsString("Total a cobrar")));
        mvc.perform(pay(next, today, "CASH", null))
                .andExpect(flash().attribute("successMessage", containsString("$25.00")))
                .andExpect(flash().attribute("successMessage", not(containsString("matrícula"))));

        assertThat(clientPayments()).filteredOn(p -> p.getConcept() == PaymentConcept.ENROLLMENT).hasSize(1);
    }

    @Test
    void membershipCannotBePaidTwice() throws Exception {
        mvc.perform(pay(membership, today, "CASH", null)).andExpect(redirectedUrl("/clients/" + client.getId()));

        mvc.perform(get("/payments/new").param("membershipId", membership.getId().toString()))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("ya tiene su pago registrado")));
        mvc.perform(pay(membership, today, "CASH", null))
                .andExpect(content().string(containsString("ya tiene su pago registrado")));

        assertThat(clientPayments()).filteredOn(p -> p.getConcept() == PaymentConcept.MEMBERSHIP).hasSize(1);
    }

    @Test
    void legacyPartialPaymentMustBeVoidedBeforePayingInFull() throws Exception {
        data.payment(membership, "10.00", today, PaymentMethod.CASH, null);

        mvc.perform(get("/payments/new").param("membershipId", membership.getId().toString()))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("pago parcial del modelo anterior")));
    }

    @Test
    void rejectsMissingDataAndInvalidDates() throws Exception {
        mvc.perform(post("/payments").with(csrf()).param("membershipId", membership.getId().toString()))
                .andExpect(view().name("payments/form"))
                .andExpect(model().attributeHasFieldErrors("form", "paymentDate", "method"));
        mvc.perform(pay(membership, today.plusDays(1), "CASH", null))
                .andExpect(content().string(containsString("no puede ser futura")));
        mvc.perform(pay(membership, today.minusDays(31), "CASH", null))
                .andExpect(content().string(containsString("no puede ser anterior")));

        assertThat(clientPayments()).isEmpty();
    }

    @Test
    void referenceIsRequiredForCardAndUniqueAmongMembershipPayments() throws Exception {
        mvc.perform(pay(membership, today, "CARD", ""))
                .andExpect(model().attributeHasFieldErrorCode("form", "reference", "invalid"));

        mvc.perform(pay(membership, today, "CARD", "VOU-777")).andExpect(redirectedUrl("/clients/" + client.getId()));
        // La matrícula cobrada en la misma operación comparte la referencia
        assertThat(clientPayments()).allMatch(p -> "VOU-777".equals(p.getReference()));

        Membership other = data.membership(data.client("Mario", "Demo"), monthly, today, today.plusDays(29));
        mvc.perform(pay(other, today, "TRANSFER", " vou-777 "))
                .andExpect(model().attributeHasFieldErrorCode("form", "reference", "duplicate"));
    }

    @Test
    void cancelledMembershipCannotBePaidAndPaidMembershipCannotBeCancelled() throws Exception {
        data.payment(membership, "25.00", today, PaymentMethod.CASH, null);
        mvc.perform(post("/memberships/{id}/cancel", membership.getId()).with(csrf())
                        .with(user("admin").roles("ADMIN"))
                        .header("Referer", "http://localhost/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("con pagos registrados")));
        assertThat(membership.isCancelled()).isFalse();

        Membership other = data.membership(data.client("Mario", "Demo"), monthly, today.plusDays(40), today.plusDays(69));
        other.cancel();
        mvc.perform(pay(other, today, "CASH", null))
                .andExpect(content().string(containsString("membresía cancelada")));
    }

    @Test
    void historyFiltersByClientDateMethodAndConceptWithTotal() throws Exception {
        Client other = data.client("Mario", "Demo");
        Membership otherMembership = data.membership(other, monthly, today, today.plusDays(29));
        data.payment(membership, "25.00", today.minusDays(10), PaymentMethod.CASH, null);
        data.enrollment(membership, "3.00", today.minusDays(10));
        data.payment(otherMembership, "25.00", today, PaymentMethod.TRANSFER, "T-1");

        mvc.perform(get("/payments"))
                .andExpect(content().string(containsString("$53.00")))
                .andExpect(content().string(containsString("(3 pagos)")));
        mvc.perform(get("/payments").param("q", "ficticia"))
                .andExpect(content().string(containsString("$28.00")))
                .andExpect(content().string(not(containsString("Mario Demo"))));
        mvc.perform(get("/payments").param("concept", "ENROLLMENT"))
                .andExpect(content().string(containsString("$3.00")))
                .andExpect(content().string(containsString("(1 pago)")));
        mvc.perform(get("/payments").param("from", today.minusDays(3).toString()).param("to", today.toString()))
                .andExpect(content().string(containsString("(1 pago)")))
                .andExpect(content().string(containsString("T-1")));
        mvc.perform(get("/payments").param("method", "TRANSFER"))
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
                .andExpect(content().string(containsString("Ingrese fechas válidas")));
        mvc.perform(get("/payments").param("method", "BITCOIN"))
                .andExpect(content().string(containsString("Método de pago no válido")));
        mvc.perform(get("/payments").param("concept", "DONACION"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Concepto no válido")));
    }

    @Test
    void pickerListsOnlyUnpaidMemberships() throws Exception {
        Membership paid = data.membership(data.client("Pagado", "Completo"), monthly, today, today.plusDays(29));
        data.payment(paid, "25.00", today, PaymentMethod.CASH, null);

        mvc.perform(get("/payments/new"))
                .andExpect(view().name("payments/select-membership"))
                .andExpect(content().string(containsString("Lucía Ficticia")))
                .andExpect(content().string(not(containsString("Pagado Completo"))));
        mvc.perform(get("/payments/new").param("q", "nadie-asi"))
                .andExpect(content().string(containsString("No hay membresías pendientes de pago")));
    }

    @Test
    void voidingThePaymentAlsoVoidsItsEnrollmentAndAllowsPayingAgain() throws Exception {
        mvc.perform(pay(membership, today, "TRANSFER", "T-500")).andExpect(redirectedUrl("/clients/" + client.getId()));
        Payment membershipPayment = clientPayments().stream()
                .filter(p -> p.getConcept() == PaymentConcept.MEMBERSHIP).findFirst().orElseThrow();

        mvc.perform(post("/payments/{id}/void", membershipPayment.getId()).with(csrf()).with(user("admin").roles("ADMIN"))
                        .param("reason", "Transferencia rechazada por el banco"))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("successMessage", containsString("junto con la matrícula")));

        assertThat(clientPayments()).allMatch(Payment::isVoided);
        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(containsString("Pendiente de pago")))
                .andExpect(content().string(containsString("Se cobrarán $3.00")));

        // Se puede volver a pagar (con la misma referencia) y la matrícula se cobra de nuevo
        mvc.perform(pay(membership, today, "TRANSFER", "t-500"))
                .andExpect(flash().attribute("successMessage", containsString("$28.00")));
        assertThat(clientPayments()).filteredOn(p -> !p.isVoided()).hasSize(2);
    }

    @Test
    void enrollmentCannotBeVoidedOnItsOwn() throws Exception {
        data.payment(membership, "25.00", today, PaymentMethod.CASH, null);
        Payment enrollment = data.enrollment(membership, "3.00", today);

        mvc.perform(get("/payments/{id}/void", enrollment.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("junto con el pago de la membresía")));
        mvc.perform(post("/payments/{id}/void", enrollment.getId()).with(csrf()).with(user("admin").roles("ADMIN"))
                        .param("reason", "Intento directo"))
                .andExpect(content().string(containsString("junto con el pago de la membresía")));
        mvc.perform(get("/clients/{id}", client.getId()).with(user("admin").roles("ADMIN")))
                .andExpect(content().string(not(containsString("/payments/" + enrollment.getId() + "/void"))));
        assertThat(enrollment.isVoided()).isFalse();
    }

    @Test
    void voidRequiresReasonAndOnlyAdmin() throws Exception {
        Payment payment = data.payment(membership, "25.00", today, PaymentMethod.CASH, null);

        mvc.perform(get("/payments/{id}/void", payment.getId())).andExpect(status().isForbidden());
        mvc.perform(post("/payments/{id}/void", payment.getId()).with(csrf()).param("reason", "Intento de empleado"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/payments/{id}/void", payment.getId()).with(csrf()).with(user("admin").roles("ADMIN"))
                        .param("reason", "  "))
                .andExpect(view().name("payments/void"))
                .andExpect(model().attributeHasFieldErrors("form", "reason"));
        assertThat(payment.isVoided()).isFalse();
        mvc.perform(get("/payments/{id}/void", 999_999).with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }

    @Test
    void historyExcludesVoidedByDefaultAndCanShowThem() throws Exception {
        data.payment(membership, "25.00", today, PaymentMethod.CASH, null);
        Membership other = data.membership(data.client("Mario", "Demo"), monthly, today, today.plusDays(29));
        data.voidedPayment(other, "25.00", today, PaymentMethod.CARD, "V-ANULADO");

        mvc.perform(get("/payments"))
                .andExpect(content().string(containsString("Total cobrado:")))
                .andExpect(content().string(containsString("(1 pago)")))
                .andExpect(content().string(not(containsString("V-ANULADO"))));
        mvc.perform(get("/payments").param("state", "VOIDED"))
                .andExpect(content().string(containsString("Total anulado:")))
                .andExpect(content().string(containsString("V-ANULADO")));
        mvc.perform(get("/payments").param("state", "ALL"))
                .andExpect(content().string(containsString("(2 pagos)")));
    }

    @Test
    void membershipWhosePaymentWasVoidedCanBeCancelled() throws Exception {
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

    private List<Payment> clientPayments() {
        payments.flush();
        return payments.findAll().stream()
                .filter(p -> p.getClient().getId().equals(client.getId()))
                .sorted(Comparator.comparing(Payment::getId))
                .toList();
    }

    private MockHttpServletRequestBuilder pay(Membership m, LocalDate date, String method, String reference) {
        MockHttpServletRequestBuilder request = post("/payments").with(csrf())
                .param("membershipId", m.getId().toString())
                .param("paymentDate", date.toString())
                .param("method", method);
        return reference == null ? request : request.param("reference", reference);
    }
}
